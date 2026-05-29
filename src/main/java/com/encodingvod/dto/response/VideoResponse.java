package com.encodingvod.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoResponse {
    private String id;
    private Long userId;
    private String title;
    private String originalFilename;
    private String sourceType;
    private String status;
    private Double durationSeconds;
    private Long originalSizeBytes;
    private Integer sourceWidth;
    private Integer sourceHeight;
    private String masterPlaylistPath;
    private String streamUrl;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<RenditionResponse> renditions;
    private JobStatusResponse currentJob;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RenditionResponse {
        private Long id;
        private String label;
        private Integer width;
        private Integer height;
        private Integer bitrateKbps;
        private Integer audioBitrateKbps;
        private Long sizeBytes;
        private String status;
        private String streamUrl;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class JobStatusResponse {
        private Long jobId;
        private String status;
        private Integer progress;
        private String currentStage;
        private String errorMessage;
        private Integer retryCount;
    }
}
