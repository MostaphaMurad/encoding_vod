package com.encodingvod.service;

import com.encodingvod.dto.response.AnalyticsResponse;
import com.encodingvod.dto.response.DashboardResponse;
import com.encodingvod.model.VideoAnalytics;
import com.encodingvod.repository.EncodingJobRepository;
import com.encodingvod.repository.UserRepository;
import com.encodingvod.repository.VideoAnalyticsRepository;
import com.encodingvod.repository.VideoRenditionRepository;
import com.encodingvod.repository.VideoRepository;
import com.encodingvod.model.EncodingJob;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final VideoAnalyticsRepository analyticsRepository;
    private final VideoRepository videoRepository;
    private final VideoRenditionRepository renditionRepository;
    private final EncodingJobRepository jobRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;

    public void recordView(String videoId, String resolutionLabel, long bytesServed,
                           String ipAddress, String userAgent, Long userId) {
        VideoAnalytics event = VideoAnalytics.builder()
                .videoId(videoId)
                .resolutionLabel(resolutionLabel)
                .bytesServed(bytesServed)
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .userId(userId)
                .build();
        analyticsRepository.save(event);
    }

    public AnalyticsResponse getVideoStats(String videoId) {
        var video = videoRepository.findById(videoId).orElse(null);
        String title = video != null ? video.getTitle() : videoId;

        long totalViews = analyticsRepository.countByVideoId(videoId);
        long totalBytes = analyticsRepository.sumBytesServedByVideoId(videoId);

        List<VideoAnalytics> all = analyticsRepository.findAll().stream()
                .filter(a -> videoId.equals(a.getVideoId()))
                .toList();

        Map<String, Long> viewsByRes = all.stream()
                .collect(Collectors.groupingBy(
                        a -> a.getResolutionLabel() != null ? a.getResolutionLabel() : "unknown",
                        Collectors.counting()));

        Map<String, Long> bytesByRes = all.stream()
                .collect(Collectors.groupingBy(
                        a -> a.getResolutionLabel() != null ? a.getResolutionLabel() : "unknown",
                        Collectors.summingLong(a -> a.getBytesServed() != null ? a.getBytesServed() : 0L)));

        List<AnalyticsResponse.ResolutionStat> byResolution = viewsByRes.entrySet().stream()
                .map(e -> AnalyticsResponse.ResolutionStat.builder()
                        .label(e.getKey())
                        .views(e.getValue())
                        .bytesServed(bytesByRes.getOrDefault(e.getKey(), 0L))
                        .build())
                .collect(Collectors.toList());

        return AnalyticsResponse.builder()
                .videoId(videoId)
                .videoTitle(title)
                .totalViews(totalViews)
                .totalBytesServed(totalBytes)
                .totalBandwidthFormatted(storageService.formatBytes(totalBytes))
                .byResolution(byResolution)
                .build();
    }

    public DashboardResponse getDashboard() {
        long totalVideos = videoRepository.count();
        long totalUsers = userRepository.count();
        long totalJobs = jobRepository.count();
        long queued = jobRepository.countByStatus(EncodingJob.Status.QUEUED);
        long running = jobRepository.countByStatus(EncodingJob.Status.RUNNING);
        long failed = jobRepository.countByStatus(EncodingJob.Status.FAILED);
        long totalBytes = analyticsRepository.sumTotalBytesServed();
        long totalViews = analyticsRepository.count();
        long storageUsed = storageService.calculateTotalStorageUsed();

        return DashboardResponse.builder()
                .totalVideos(totalVideos)
                .totalUsers(totalUsers)
                .totalJobs(totalJobs)
                .queuedJobs(queued)
                .runningJobs(running)
                .failedJobs(failed)
                .totalBytesServed(totalBytes)
                .totalBandwidthFormatted(storageService.formatBytes(totalBytes))
                .totalViews(totalViews)
                .storageUsedBytes(storageUsed)
                .storageUsedFormatted(storageService.formatBytes(storageUsed))
                .build();
    }
}
