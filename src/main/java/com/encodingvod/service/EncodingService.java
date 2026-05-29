package com.encodingvod.service;

import com.encodingvod.config.AppProperties;
import com.encodingvod.exception.EncodingException;
import com.encodingvod.model.EncodingJob;
import com.encodingvod.model.Video;
import com.encodingvod.model.VideoRendition;
import com.encodingvod.repository.EncodingJobRepository;
import com.encodingvod.repository.VideoRenditionRepository;
import com.encodingvod.repository.VideoRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class EncodingService {

    private final AppProperties appProperties;
    private final VideoRepository videoRepository;
    private final EncodingJobRepository jobRepository;
    private final VideoRenditionRepository renditionRepository;
    private final StorageService storageService;

    // Track running processes for cancellation
    private final Map<Long, Process> runningProcesses = new ConcurrentHashMap<>();

    // Encoding profiles in order
    private static final List<EncodingProfile> PROFILES = List.of(
        new EncodingProfile("360p",  640,  360,  800,  96),
        new EncodingProfile("480p",  854,  480, 1400, 128),
        new EncodingProfile("720p", 1280,  720, 2800, 128),
        new EncodingProfile("1080p",1920, 1080, 5000, 192)
    );

    record EncodingProfile(String label, int width, int height, int videoBitrateKbps, int audioBitrateKbps) {}

    @Transactional
    public void encode(EncodingJob job) {
        String videoId = job.getVideoId();
        Video video = videoRepository.findById(videoId)
                .orElseThrow(() -> new EncodingException("Video not found: " + videoId));

        String inputPath = video.getOriginalPath();

        // Probe source
        ProbeResult probe = probe(inputPath);
        video.setDurationSeconds(probe.duration());
        video.setSourceWidth(probe.width());
        video.setSourceHeight(probe.height());
        video.setStatus(Video.Status.PROCESSING);
        videoRepository.save(video);

        // Determine applicable profiles
        List<EncodingProfile> applicable = PROFILES.stream()
                .filter(p -> p.height() <= probe.height())
                .toList();

        if (applicable.isEmpty()) {
            throw new EncodingException("No applicable profiles for source resolution " + probe.width() + "x" + probe.height());
        }

        // Create storage dirs
        String[] labels = applicable.stream().map(EncodingProfile::label).toArray(String[]::new);
        try {
            storageService.createVideoDirectories(videoId, labels);
        } catch (IOException e) {
            throw new EncodingException("Failed to create output directories", e);
        }

        // Save rendition records
        List<VideoRendition> renditions = new ArrayList<>();
        for (EncodingProfile profile : applicable) {
            Path outputDir = storageService.getRenditionDir(videoId, profile.label());
            VideoRendition rendition = VideoRendition.builder()
                    .videoId(videoId)
                    .label(profile.label())
                    .width(profile.width())
                    .height(profile.height())
                    .bitrateKbps(profile.videoBitrateKbps())
                    .audioBitrateKbps(profile.audioBitrateKbps())
                    .outputDir(outputDir.toString())
                    .playlistPath(outputDir.resolve("index.m3u8").toString())
                    .status(VideoRendition.Status.PENDING)
                    .build();
            renditions.add(renditionRepository.save(rendition));
        }

        // Encode each profile
        int totalProfiles = applicable.size();
        for (int i = 0; i < applicable.size(); i++) {
            EncodingProfile profile = applicable.get(i);
            VideoRendition rendition = renditions.get(i);

            updateJob(job, EncodingJob.Status.RUNNING,
                    (i * 100) / totalProfiles,
                    "Encoding " + profile.label());

            rendition.setStatus(VideoRendition.Status.ENCODING);
            renditionRepository.save(rendition);

            try {
                encodeProfile(job, inputPath, videoId, profile, probe.duration(), i, totalProfiles);
                rendition.setStatus(VideoRendition.Status.DONE);
                rendition.setSizeBytes(storageService.calculateDirectorySize(rendition.getOutputDir()));
                renditionRepository.save(rendition);
            } catch (IOException | InterruptedException e) {
                rendition.setStatus(VideoRendition.Status.FAILED);
                renditionRepository.save(rendition);
                throw new EncodingException("Encoding failed for profile " + profile.label(), e);
            }
        }

        // Build master playlist
        String masterPath = buildMasterPlaylist(videoId, renditions);
        video.setMasterPlaylistPath(masterPath);
        video.setStatus(Video.Status.READY);
        videoRepository.save(video);

        // Delete source if configured
        if (appProperties.getEncoding().isDeleteSourceAfterEncoding()) {
            storageService.deleteFile(inputPath);
        }
    }

    private void encodeProfile(EncodingJob job, String inputPath, String videoId,
                               EncodingProfile profile, double totalDuration,
                               int profileIndex, int totalProfiles) throws IOException, InterruptedException {
        Path outputDir = storageService.getRenditionDir(videoId, profile.label());
        Path playlistPath = outputDir.resolve("index.m3u8");
        Path segmentPattern = outputDir.resolve("%03d.ts");

        List<String> cmd = buildFfmpegCommand(inputPath, profile, playlistPath, segmentPattern);
        log.info("FFmpeg command: {}", String.join(" ", cmd));

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);
        Process process = pb.start();
        runningProcesses.put(job.getId(), process);

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                // Parse FFmpeg progress: "time=HH:MM:SS.ms"
                if (line.contains("time=")) {
                    double elapsed = parseTime(line);
                    if (totalDuration > 0) {
                        int profileProgress = (int) Math.min(100, (elapsed / totalDuration) * 100);
                        int overallProgress = (profileIndex * 100 + profileProgress) / totalProfiles;
                        updateJobProgress(job, overallProgress, "Encoding " + profile.label() + " (" + profileProgress + "%)");
                    }
                }
                log.debug("[ffmpeg {}] {}", profile.label(), line);
            }
        }

        int exitCode = process.waitFor();
        runningProcesses.remove(job.getId());

        if (exitCode != 0) {
            throw new EncodingException("FFmpeg exited with code " + exitCode + " for profile " + profile.label());
        }
    }

    private List<String> buildFfmpegCommand(String inputPath, EncodingProfile profile,
                                             Path playlistPath, Path segmentPattern) {
        String ffmpeg = appProperties.getEncoding().getFfmpegPath();
        int segDuration = appProperties.getEncoding().getSegmentDuration();

        return List.of(
            ffmpeg,
            "-i", inputPath,
            "-vf", "scale=" + profile.width() + ":" + profile.height(),
            "-c:v", "libx264",
            "-preset", "veryfast",
            "-b:v", profile.videoBitrateKbps() + "k",
            "-maxrate", (profile.videoBitrateKbps() * 2) + "k",
            "-bufsize", (profile.videoBitrateKbps() * 4) + "k",
            "-c:a", "aac",
            "-b:a", profile.audioBitrateKbps() + "k",
            "-hls_time", String.valueOf(segDuration),
            "-hls_playlist_type", "vod",
            "-hls_segment_filename", segmentPattern.toString(),
            "-hls_flags", "independent_segments",
            "-f", "hls",
            playlistPath.toString()
        );
    }

    public String buildMasterPlaylist(String videoId, List<VideoRendition> renditions) {
        Path masterPath = storageService.getVideoDir(videoId).resolve("master.m3u8");
        StringBuilder sb = new StringBuilder();
        sb.append("#EXTM3U\n");
        sb.append("#EXT-X-VERSION:3\n\n");

        for (VideoRendition r : renditions) {
            if (r.getStatus() == VideoRendition.Status.DONE) {
                int bandwidth = r.getBitrateKbps() * 1000 + r.getAudioBitrateKbps() * 1000;
                sb.append(String.format("#EXT-X-STREAM-INF:BANDWIDTH=%d,RESOLUTION=%dx%d,NAME=\"%s\"\n",
                        bandwidth, r.getWidth(), r.getHeight(), r.getLabel()));
                sb.append(r.getLabel()).append("/index.m3u8\n\n");
            }
        }

        try {
            Files.writeString(masterPath, sb.toString());
            log.info("Master playlist written: {}", masterPath);
            return masterPath.toString();
        } catch (IOException e) {
            throw new EncodingException("Failed to write master playlist", e);
        }
    }

    public ProbeResult probe(String inputPath) {
        String ffprobe = appProperties.getEncoding().getFfprobePath();
        List<String> cmd = List.of(
            ffprobe,
            "-v", "quiet",
            "-print_format", "json",
            "-show_streams",
            "-show_format",
            inputPath
        );
        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(false);
            Process process = pb.start();
            String json = new String(process.getInputStream().readAllBytes());
            process.waitFor();

            ObjectMapper mapper = new ObjectMapper();
            JsonNode root = mapper.readTree(json);

            double duration = 0;
            int width = 0, height = 0;

            JsonNode format = root.path("format");
            if (format.has("duration")) {
                duration = format.get("duration").asDouble();
            }

            JsonNode streams = root.path("streams");
            for (JsonNode stream : streams) {
                if ("video".equals(stream.path("codec_type").asText())) {
                    width = stream.path("width").asInt();
                    height = stream.path("height").asInt();
                    if (duration == 0 && stream.has("duration")) {
                        duration = stream.get("duration").asDouble();
                    }
                    break;
                }
            }

            log.info("Probed {}: {}x{} @ {}s", inputPath, width, height, duration);
            return new ProbeResult(duration, width, height);
        } catch (Exception e) {
            throw new EncodingException("ffprobe failed for: " + inputPath, e);
        }
    }

    public void cancelJob(Long jobId) {
        Process p = runningProcesses.get(jobId);
        if (p != null && p.isAlive()) {
            p.destroyForcibly();
            runningProcesses.remove(jobId);
            log.info("Cancelled FFmpeg process for jobId={}", jobId);
        }
    }

    private void updateJob(EncodingJob job, EncodingJob.Status status, int progress, String stage) {
        job.setStatus(status);
        job.setProgress(progress);
        job.setCurrentStage(stage);
        if (status == EncodingJob.Status.RUNNING && job.getStartedAt() == null) {
            job.setStartedAt(LocalDateTime.now());
        }
        jobRepository.save(job);
    }

    private void updateJobProgress(EncodingJob job, int progress, String stage) {
        job.setProgress(progress);
        job.setCurrentStage(stage);
        jobRepository.save(job);
    }

    private double parseTime(String line) {
        try {
            int idx = line.indexOf("time=");
            if (idx < 0) return 0;
            String timeStr = line.substring(idx + 5, idx + 16).trim();
            String[] parts = timeStr.split(":");
            if (parts.length == 3) {
                return Integer.parseInt(parts[0]) * 3600
                     + Integer.parseInt(parts[1]) * 60
                     + Double.parseDouble(parts[2]);
            }
        } catch (Exception ignored) {}
        return 0;
    }

    public record ProbeResult(double duration, int width, int height) {}
}
