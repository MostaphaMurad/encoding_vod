package com.encodingvod.controller;

import com.encodingvod.dto.response.AnalyticsResponse;
import com.encodingvod.dto.response.DashboardResponse;
import com.encodingvod.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/analytics")
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/videos/{id}")
    public ResponseEntity<AnalyticsResponse> videoStats(@PathVariable String id) {
        return ResponseEntity.ok(analyticsService.getVideoStats(id));
    }

    @GetMapping("/dashboard")
    public ResponseEntity<DashboardResponse> dashboard() {
        return ResponseEntity.ok(analyticsService.getDashboard());
    }
}
