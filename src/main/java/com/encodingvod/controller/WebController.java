package com.encodingvod.controller;

import com.encodingvod.dto.request.FromUrlRequest;
import com.encodingvod.model.EncodingJob;
import com.encodingvod.model.User;
import com.encodingvod.model.Video;
import com.encodingvod.repository.EncodingJobRepository;
import com.encodingvod.repository.UserRepository;
import com.encodingvod.repository.VideoRenditionRepository;
import com.encodingvod.service.AnalyticsService;
import com.encodingvod.service.JobQueueService;
import com.encodingvod.service.StorageService;
import com.encodingvod.service.VideoService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;

@Controller
@RequiredArgsConstructor
@Slf4j
public class WebController {

    private final VideoService videoService;
    private final AnalyticsService analyticsService;
    private final JobQueueService jobQueueService;
    private final EncodingJobRepository jobRepository;
    private final VideoRenditionRepository renditionRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;

    // ── Login ─────────────────────────────────────────────────────────────────
    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/")
    public String root() {
        return "redirect:/ui/dashboard";
    }

    // ── Dashboard ─────────────────────────────────────────────────────────────
    @GetMapping("/ui/dashboard")
    public String dashboard(Model model) {
        var stats = analyticsService.getDashboard();
        model.addAttribute("stats", stats);
        model.addAttribute("page", "dashboard");
        return "dashboard";
    }

    // ── Videos List ──────────────────────────────────────────────────────────
    @GetMapping("/ui/videos")
    public String videosList(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "15") int size,
            Model model) {

        Page<Video> videos = videoService.listVideos(null,
                PageRequest.of(page, size, Sort.by("createdAt").descending()));

        model.addAttribute("videos", videos);
        model.addAttribute("currentPage", page);
        model.addAttribute("page", "videos");
        return "videos/index";
    }

    // ── Upload ────────────────────────────────────────────────────────────────
    @PostMapping("/ui/videos/upload")
    public String uploadVideo(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "priority", defaultValue = "0") int priority,
            @AuthenticationPrincipal UserDetails userDetails,
            RedirectAttributes redirectAttrs) {

        try {
            User user = getUser(userDetails);
            Video video = videoService.uploadVideo(file, user.getId(), title, priority);
            redirectAttrs.addFlashAttribute("success",
                    "Video \"" + video.getTitle() + "\" uploaded — encoding queued.");
        } catch (IOException e) {
            redirectAttrs.addFlashAttribute("error", "Upload failed: " + e.getMessage());
        }
        return "redirect:/ui/videos";
    }

    // ── From URL ──────────────────────────────────────────────────────────────
    @PostMapping("/ui/videos/from-url")
    public String fromUrl(
            @RequestParam("url") String url,
            @RequestParam("title") String title,
            @RequestParam(value = "priority", defaultValue = "0") int priority,
            @AuthenticationPrincipal UserDetails userDetails,
            RedirectAttributes redirectAttrs) {

        try {
            User user = getUser(userDetails);
            FromUrlRequest req = new FromUrlRequest();
            req.setUrl(url);
            req.setTitle(title);
            req.setPriority(priority);
            Video video = videoService.fromUrl(req, user.getId());
            redirectAttrs.addFlashAttribute("success",
                    "Video \"" + video.getTitle() + "\" queued from URL.");
        } catch (Exception e) {
            redirectAttrs.addFlashAttribute("error", "Failed: " + e.getMessage());
        }
        return "redirect:/ui/videos";
    }

    // ── Video Detail ──────────────────────────────────────────────────────────
    @GetMapping("/ui/videos/{id}")
    public String videoDetail(@PathVariable String id, Model model) {
        Video video = videoService.getVideo(id);
        var renditions = renditionRepository.findByVideoId(id);
        var job = jobRepository.findFirstByVideoId(id).orElse(null);

        model.addAttribute("video", video);
        model.addAttribute("renditions", renditions);
        model.addAttribute("job", job);
        model.addAttribute("analytics", analyticsService.getVideoStats(id));
        model.addAttribute("page", "videos");
        return "videos/detail";
    }

    // ── Delete Video ──────────────────────────────────────────────────────────
    @PostMapping("/ui/videos/{id}/delete")
    public String deleteVideo(@PathVariable String id, RedirectAttributes redirectAttrs) {
        try {
            videoService.deleteVideo(id);
            redirectAttrs.addFlashAttribute("success", "Video deleted successfully.");
        } catch (Exception e) {
            redirectAttrs.addFlashAttribute("error", "Delete failed: " + e.getMessage());
        }
        return "redirect:/ui/videos";
    }

    // ── Jobs List ─────────────────────────────────────────────────────────────
    @GetMapping("/ui/jobs")
    public String jobsList(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status,
            Model model) {

        PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        Page<EncodingJob> jobs;

        if (status != null && !status.isBlank()) {
            try {
                jobs = jobRepository.findByStatus(EncodingJob.Status.valueOf(status.toUpperCase()), pageable);
            } catch (IllegalArgumentException e) {
                jobs = jobRepository.findAllByOrderByCreatedAtDesc(pageable);
            }
        } else {
            jobs = jobRepository.findAllByOrderByCreatedAtDesc(pageable);
        }

        model.addAttribute("jobs", jobs);
        model.addAttribute("currentPage", page);
        model.addAttribute("statusFilter", status);
        model.addAttribute("statuses", EncodingJob.Status.values());
        model.addAttribute("page", "jobs");
        return "jobs/index";
    }

    // ── Cancel Job ────────────────────────────────────────────────────────────
    @PostMapping("/ui/jobs/{id}/cancel")
    public String cancelJob(@PathVariable Long id, RedirectAttributes redirectAttrs) {
        try {
            jobQueueService.cancelJob(id);
            redirectAttrs.addFlashAttribute("success", "Job #" + id + " cancelled.");
        } catch (Exception e) {
            redirectAttrs.addFlashAttribute("error", "Cancel failed: " + e.getMessage());
        }
        return "redirect:/ui/jobs";
    }

    // ── Retry Job ─────────────────────────────────────────────────────────────
    @PostMapping("/ui/jobs/{id}/retry")
    public String retryJob(@PathVariable Long id, RedirectAttributes redirectAttrs) {
        try {
            jobQueueService.retryJob(id);
            redirectAttrs.addFlashAttribute("success", "Job #" + id + " re-queued.");
        } catch (Exception e) {
            redirectAttrs.addFlashAttribute("error", "Retry failed: " + e.getMessage());
        }
        return "redirect:/ui/jobs";
    }

    // ── Analytics ─────────────────────────────────────────────────────────────
    @GetMapping("/ui/analytics")
    public String analytics(Model model) {
        var dashboard = analyticsService.getDashboard();
        model.addAttribute("stats", dashboard);
        model.addAttribute("page", "analytics");
        return "analytics";
    }

    // ── Helper ────────────────────────────────────────────────────────────────
    private User getUser(UserDetails userDetails) {
        return userRepository.findByEmail(userDetails.getUsername())
                .orElseThrow(() -> new RuntimeException("Authenticated user not found"));
    }
}
