package com.encodingvod.controller;

import com.encodingvod.exception.ResourceNotFoundException;
import com.encodingvod.service.AnalyticsService;
import com.encodingvod.service.StorageService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

@RestController
@RequestMapping("/stream")
@RequiredArgsConstructor
@Slf4j
public class StreamController {

    private final StorageService storageService;
    private final AnalyticsService analyticsService;

    @GetMapping("/{videoId}/master.m3u8")
    public ResponseEntity<Resource> masterPlaylist(@PathVariable String videoId) {
        Path filePath = storageService.getVideoDir(videoId).resolve("master.m3u8");
        return serveFile(filePath, "application/vnd.apple.mpegurl");
    }

    @GetMapping("/{videoId}/{resolution}/index.m3u8")
    public ResponseEntity<Resource> renditionPlaylist(
            @PathVariable String videoId,
            @PathVariable String resolution) {
        Path filePath = storageService.getRenditionDir(videoId, resolution).resolve("index.m3u8");
        return serveFile(filePath, "application/vnd.apple.mpegurl");
    }

    @GetMapping("/{videoId}/{resolution}/{segment}.ts")
    public ResponseEntity<Resource> segment(
            @PathVariable String videoId,
            @PathVariable String resolution,
            @PathVariable String segment,
            HttpServletRequest request,
            @AuthenticationPrincipal UserDetails userDetails) throws IOException {

        Path filePath = storageService.getRenditionDir(videoId, resolution).resolve(segment + ".ts");
        if (!Files.exists(filePath)) {
            throw new ResourceNotFoundException("Segment not found: " + segment);
        }

        long fileSize = Files.size(filePath);

        // Record analytics asynchronously (best-effort)
        try {
            Long userId = null;
            if (userDetails != null) {
                // Could look up user by email, skip for performance
            }
            analyticsService.recordView(videoId, resolution, fileSize,
                    getClientIp(request), request.getHeader("User-Agent"), userId);
        } catch (Exception e) {
            log.warn("Analytics recording failed: {}", e.getMessage());
        }

        return serveFile(filePath, "video/MP2T");
    }

    private ResponseEntity<Resource> serveFile(Path filePath, String contentType) {
        if (!Files.exists(filePath)) {
            throw new ResourceNotFoundException("File not found: " + filePath.getFileName());
        }
        Resource resource = new FileSystemResource(filePath.toFile());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, contentType)
                .header(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "*")
                .header(HttpHeaders.CACHE_CONTROL, "public, max-age=3600")
                .body(resource);
    }

    private String getClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isEmpty()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
