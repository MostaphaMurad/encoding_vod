package com.encodingvod.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardResponse {
    private long totalVideos;
    private long totalUsers;
    private long totalJobs;
    private long queuedJobs;
    private long runningJobs;
    private long failedJobs;
    private long totalBytesServed;
    private String totalBandwidthFormatted;
    private long totalViews;
    private long storageUsedBytes;
    private String storageUsedFormatted;
}
