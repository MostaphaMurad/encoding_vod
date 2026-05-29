package com.encodingvod.controller;

import com.encodingvod.dto.response.JobResponse;
import com.encodingvod.exception.ResourceNotFoundException;
import com.encodingvod.model.EncodingJob;
import com.encodingvod.model.Video;
import com.encodingvod.repository.EncodingJobRepository;
import com.encodingvod.repository.VideoRepository;
import com.encodingvod.service.JobQueueService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/jobs")
@RequiredArgsConstructor
public class JobController {

    private final EncodingJobRepository jobRepository;
    private final VideoRepository videoRepository;
    private final JobQueueService jobQueueService;

    @GetMapping
    public ResponseEntity<Page<JobResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String status) {

        PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        Page<EncodingJob> jobs;

        if (status != null) {
            try {
                EncodingJob.Status s = EncodingJob.Status.valueOf(status.toUpperCase());
                jobs = jobRepository.findByStatus(s, pageable);
            } catch (IllegalArgumentException e) {
                jobs = jobRepository.findAllByOrderByCreatedAtDesc(pageable);
            }
        } else {
            jobs = jobRepository.findAllByOrderByCreatedAtDesc(pageable);
        }

        return ResponseEntity.ok(jobs.map(this::toResponse));
    }

    @GetMapping("/{id}")
    public ResponseEntity<JobResponse> get(@PathVariable Long id) {
        EncodingJob job = jobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Job", id.toString()));
        return ResponseEntity.ok(toResponse(job));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<JobResponse> cancel(@PathVariable Long id) {
        EncodingJob job = jobQueueService.cancelJob(id);
        return ResponseEntity.ok(toResponse(job));
    }

    @PostMapping("/{id}/retry")
    public ResponseEntity<JobResponse> retry(@PathVariable Long id) {
        EncodingJob job = jobQueueService.retryJob(id);
        return ResponseEntity.ok(toResponse(job));
    }

    private JobResponse toResponse(EncodingJob job) {
        String videoTitle = videoRepository.findById(job.getVideoId())
                .map(Video::getTitle).orElse(job.getVideoId());
        return JobResponse.builder()
                .id(job.getId())
                .videoId(job.getVideoId())
                .videoTitle(videoTitle)
                .status(job.getStatus().name())
                .priority(job.getPriority())
                .progress(job.getProgress())
                .currentStage(job.getCurrentStage())
                .errorMessage(job.getErrorMessage())
                .retryCount(job.getRetryCount())
                .maxRetries(job.getMaxRetries())
                .startedAt(job.getStartedAt())
                .completedAt(job.getCompletedAt())
                .createdAt(job.getCreatedAt())
                .build();
    }
}
