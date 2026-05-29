package com.encodingvod.service;

import com.encodingvod.config.AppProperties;
import com.encodingvod.dto.request.FromPathRequest;
import com.encodingvod.dto.request.FromUrlRequest;
import com.encodingvod.dto.response.VideoResponse;
import com.encodingvod.exception.BadRequestException;
import com.encodingvod.exception.ResourceNotFoundException;
import com.encodingvod.model.EncodingJob;
import com.encodingvod.model.Video;
import com.encodingvod.model.VideoRendition;
import com.encodingvod.repository.EncodingJobRepository;
import com.encodingvod.repository.VideoRenditionRepository;
import com.encodingvod.repository.VideoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class VideoService {

    private final VideoRepository videoRepository;
    private final EncodingJobRepository encodingJobRepository;
    private final VideoRenditionRepository renditionRepository;
    private final StorageService storageService;
    private final AppProperties appProperties;

    @Transactional
    public Video uploadVideo(MultipartFile file, Long userId, String title, int priority) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("File must not be empty");
        }
        storageService.init();
        String videoId = UUID.randomUUID().toString();
        String originalFilename = file.getOriginalFilename();

        // Save to uploads dir
        Path uploadPath = storageService.getUploadDir().resolve(videoId + "_" + originalFilename);
        Files.copy(file.getInputStream(), uploadPath, StandardCopyOption.REPLACE_EXISTING);

        Video video = Video.builder()
                .id(videoId)
                .userId(userId)
                .title(title != null ? title : originalFilename)
                .originalFilename(originalFilename)
                .originalPath(uploadPath.toString())
                .sourceType(Video.SourceType.UPLOAD)
                .originalSizeBytes(file.getSize())
                .status(Video.Status.PENDING)
                .build();
        video = videoRepository.save(video);

        createJob(videoId, priority);
        return video;
    }

    @Transactional
    public Video fromUrl(FromUrlRequest request, Long userId) throws IOException {
        storageService.init();
        String videoId = UUID.randomUUID().toString();
        String filename = extractFilename(request.getUrl());
        Path downloadPath = storageService.getUploadDir().resolve(videoId + "_" + filename);

        log.info("Downloading video from URL: {}", request.getUrl());
        try (var in = new URL(request.getUrl()).openStream()) {
            Files.copy(in, downloadPath, StandardCopyOption.REPLACE_EXISTING);
        }

        Video video = Video.builder()
                .id(videoId)
                .userId(userId)
                .title(request.getTitle())
                .originalFilename(filename)
                .originalPath(downloadPath.toString())
                .sourceType(Video.SourceType.URL)
                .sourceUrl(request.getUrl())
                .originalSizeBytes(Files.size(downloadPath))
                .status(Video.Status.PENDING)
                .build();
        video = videoRepository.save(video);
        createJob(videoId, request.getPriority());
        return video;
    }

    @Transactional
    public Video fromPath(FromPathRequest request, Long userId) {
        Path path = Path.of(request.getPath());
        if (!Files.exists(path)) {
            throw new BadRequestException("File not found at path: " + request.getPath());
        }
        if (!Files.isRegularFile(path)) {
            throw new BadRequestException("Path is not a regular file: " + request.getPath());
        }

        String videoId = UUID.randomUUID().toString();
        Video video = Video.builder()
                .id(videoId)
                .userId(userId)
                .title(request.getTitle())
                .originalFilename(path.getFileName().toString())
                .originalPath(request.getPath())
                .sourceType(Video.SourceType.LOCAL_PATH)
                .status(Video.Status.PENDING)
                .build();

        try {
            video.setOriginalSizeBytes(Files.size(path));
        } catch (IOException e) {
            log.warn("Could not read file size for path: {}", request.getPath());
        }

        video = videoRepository.save(video);
        createJob(videoId, request.getPriority());
        return video;
    }

    @Transactional
    public void deleteVideo(String videoId) {
        Video video = videoRepository.findById(videoId)
                .orElseThrow(() -> new ResourceNotFoundException("Video", videoId));
        storageService.deleteVideoDirectory(videoId);
        if (video.getOriginalPath() != null) {
            storageService.deleteFile(video.getOriginalPath());
        }
        videoRepository.delete(video);
        log.info("Video deleted: {}", videoId);
    }

    public Video getVideo(String videoId) {
        return videoRepository.findById(videoId)
                .orElseThrow(() -> new ResourceNotFoundException("Video", videoId));
    }

    public Page<Video> listVideos(Long userId, Pageable pageable) {
        if (userId != null) {
            return videoRepository.findByUserId(userId, pageable);
        }
        return videoRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    public VideoResponse toResponse(Video video, String baseUrl) {
        List<VideoResponse.RenditionResponse> renditions = renditionRepository.findByVideoId(video.getId())
                .stream()
                .map(r -> VideoResponse.RenditionResponse.builder()
                        .id(r.getId())
                        .label(r.getLabel())
                        .width(r.getWidth())
                        .height(r.getHeight())
                        .bitrateKbps(r.getBitrateKbps())
                        .audioBitrateKbps(r.getAudioBitrateKbps())
                        .sizeBytes(r.getSizeBytes())
                        .status(r.getStatus().name())
                        .streamUrl(baseUrl + "/stream/" + video.getId() + "/" + r.getLabel() + "/index.m3u8")
                        .build())
                .collect(Collectors.toList());

        EncodingJob job = encodingJobRepository.findFirstByVideoId(video.getId()).orElse(null);
        VideoResponse.JobStatusResponse jobStatus = null;
        if (job != null) {
            jobStatus = VideoResponse.JobStatusResponse.builder()
                    .jobId(job.getId())
                    .status(job.getStatus().name())
                    .progress(job.getProgress())
                    .currentStage(job.getCurrentStage())
                    .errorMessage(job.getErrorMessage())
                    .retryCount(job.getRetryCount())
                    .build();
        }

        return VideoResponse.builder()
                .id(video.getId())
                .userId(video.getUserId())
                .title(video.getTitle())
                .originalFilename(video.getOriginalFilename())
                .sourceType(video.getSourceType().name())
                .status(video.getStatus().name())
                .durationSeconds(video.getDurationSeconds())
                .originalSizeBytes(video.getOriginalSizeBytes())
                .sourceWidth(video.getSourceWidth())
                .sourceHeight(video.getSourceHeight())
                .masterPlaylistPath(video.getMasterPlaylistPath())
                .streamUrl(video.getStatus() == Video.Status.READY
                        ? baseUrl + "/stream/" + video.getId() + "/master.m3u8" : null)
                .createdAt(video.getCreatedAt())
                .updatedAt(video.getUpdatedAt())
                .renditions(renditions)
                .currentJob(jobStatus)
                .build();
    }

    private void createJob(String videoId, int priority) {
        EncodingJob job = EncodingJob.builder()
                .videoId(videoId)
                .priority(priority)
                .status(EncodingJob.Status.QUEUED)
                .maxRetries(appProperties.getEncoding().getMaxRetries())
                .build();
        encodingJobRepository.save(job);
        log.info("Encoding job created for videoId={} priority={}", videoId, priority);
    }

    private String extractFilename(String url) {
        try {
            String path = new URL(url).getPath();
            String name = path.substring(path.lastIndexOf('/') + 1);
            return name.isEmpty() ? "video.mp4" : name;
        } catch (Exception e) {
            return "video.mp4";
        }
    }
}
