package com.encodingvod.controller;

import com.encodingvod.dto.request.FromPathRequest;
import com.encodingvod.dto.request.FromUrlRequest;
import com.encodingvod.dto.response.VideoResponse;
import com.encodingvod.model.User;
import com.encodingvod.model.Video;
import com.encodingvod.repository.UserRepository;
import com.encodingvod.service.VideoService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/videos")
@RequiredArgsConstructor
public class VideoController {

    private final VideoService videoService;
    private final UserRepository userRepository;

    @GetMapping
    public ResponseEntity<Page<VideoResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) Boolean myVideos,
            @AuthenticationPrincipal UserDetails userDetails,
            HttpServletRequest request) {

        User user = getUser(userDetails);
        Long userId = Boolean.TRUE.equals(myVideos) ? user.getId() : null;
        PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        String baseUrl = getBaseUrl(request);

        Page<VideoResponse> result = videoService.listVideos(userId, pageable)
                .map(v -> videoService.toResponse(v, baseUrl));
        return ResponseEntity.ok(result);
    }

    @GetMapping("/{id}")
    public ResponseEntity<VideoResponse> get(@PathVariable String id, HttpServletRequest request) {
        Video video = videoService.getVideo(id);
        return ResponseEntity.ok(videoService.toResponse(video, getBaseUrl(request)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable String id,
                                       @AuthenticationPrincipal UserDetails userDetails) {
        videoService.deleteVideo(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/upload")
    public ResponseEntity<VideoResponse> upload(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "priority", defaultValue = "0") int priority,
            @AuthenticationPrincipal UserDetails userDetails,
            HttpServletRequest request) throws IOException {

        User user = getUser(userDetails);
        Video video = videoService.uploadVideo(file, user.getId(), title, priority);
        return ResponseEntity.status(202).body(videoService.toResponse(video, getBaseUrl(request)));
    }

    @PostMapping("/from-url")
    public ResponseEntity<VideoResponse> fromUrl(
            @Valid @RequestBody FromUrlRequest req,
            @AuthenticationPrincipal UserDetails userDetails,
            HttpServletRequest request) throws IOException {

        User user = getUser(userDetails);
        Video video = videoService.fromUrl(req, user.getId());
        return ResponseEntity.status(202).body(videoService.toResponse(video, getBaseUrl(request)));
    }

    @PostMapping("/from-path")
    public ResponseEntity<VideoResponse> fromPath(
            @Valid @RequestBody FromPathRequest req,
            @AuthenticationPrincipal UserDetails userDetails,
            HttpServletRequest request) {

        User user = getUser(userDetails);
        Video video = videoService.fromPath(req, user.getId());
        return ResponseEntity.status(202).body(videoService.toResponse(video, getBaseUrl(request)));
    }

    @GetMapping("/{id}/status")
    public ResponseEntity<VideoResponse> status(@PathVariable String id, HttpServletRequest request) {
        Video video = videoService.getVideo(id);
        return ResponseEntity.ok(videoService.toResponse(video, getBaseUrl(request)));
    }

    private User getUser(UserDetails userDetails) {
        return userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new RuntimeException("User not found"));
    }

    private String getBaseUrl(HttpServletRequest request) {
        return request.getScheme() + "://" + request.getServerName() + ":" + request.getServerPort();
    }
}
