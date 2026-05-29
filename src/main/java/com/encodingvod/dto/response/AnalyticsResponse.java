package com.encodingvod.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnalyticsResponse {
    private String videoId;
    private String videoTitle;
    private long totalViews;
    private long totalBytesServed;
    private String totalBandwidthFormatted;
    private List<ResolutionStat> byResolution;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ResolutionStat {
        private String label;
        private long views;
        private long bytesServed;
    }
}
