package com.encodingvod.service;

import com.encodingvod.config.AppProperties;
import com.encodingvod.exception.BadRequestException;
import com.encodingvod.exception.ResourceNotFoundException;
import com.encodingvod.model.EncodingJob;
import com.encodingvod.model.User;
import com.encodingvod.model.Video;
import com.encodingvod.repository.EncodingJobRepository;
import com.encodingvod.repository.UserRepository;
import com.encodingvod.repository.VideoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
@Slf4j
public class JobQueueService {

    private final EncodingJobRepository jobRepository;
    private final VideoRepository videoRepository;
    private final UserRepository userRepository;
    private final EncodingService encodingService;
    private final EmailNotificationService emailService;
    private final AppProperties appProperties;

    // Track job IDs currently being processed to avoid double-dispatch
    private final Set<Long> processingJobs = ConcurrentHashMap.newKeySet();

    @Scheduled(fixedDelay = 5000)
    public void pollQueue() {
        List<EncodingJob> queued = jobRepository.findQueuedJobsOrderedByPriority();
        for (EncodingJob job : queued) {
            if (processingJobs.contains(job.getId())) continue;
            processingJobs.add(job.getId());
            processJobAsync(job);
        }
    }

    @Async("encodingExecutor")
    public void processJobAsync(EncodingJob job) {
        log.info("Starting encoding job id={} videoId={}", job.getId(), job.getVideoId());
        try {
            job.setStatus(EncodingJob.Status.RUNNING);
            job.setStartedAt(LocalDateTime.now());
            job.setCurrentStage("Starting");
            jobRepository.save(job);

            encodingService.encode(job);

            job.setStatus(EncodingJob.Status.COMPLETED);
            job.setProgress(100);
            job.setCurrentStage("Completed");
            job.setCompletedAt(LocalDateTime.now());
            jobRepository.save(job);

            log.info("Job completed: id={} videoId={}", job.getId(), job.getVideoId());
            notifySuccess(job);

        } catch (Exception e) {
            log.error("Job failed: id={} videoId={} error={}", job.getId(), job.getVideoId(), e.getMessage(), e);
            handleFailure(job, e.getMessage());
        } finally {
            processingJobs.remove(job.getId());
        }
    }

    @Transactional
    public EncodingJob cancelJob(Long jobId) {
        EncodingJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Job", jobId.toString()));

        if (job.getStatus() == EncodingJob.Status.COMPLETED || job.getStatus() == EncodingJob.Status.CANCELLED) {
            throw new BadRequestException("Job is already " + job.getStatus());
        }

        encodingService.cancelJob(jobId);
        job.setStatus(EncodingJob.Status.CANCELLED);
        job.setCurrentStage("Cancelled by user");
        job.setCompletedAt(LocalDateTime.now());
        jobRepository.save(job);

        // Mark video as failed
        videoRepository.findById(job.getVideoId()).ifPresent(v -> {
            v.setStatus(Video.Status.FAILED);
            videoRepository.save(v);
        });

        return job;
    }

    @Transactional
    public EncodingJob retryJob(Long jobId) {
        EncodingJob job = jobRepository.findById(jobId)
                .orElseThrow(() -> new ResourceNotFoundException("Job", jobId.toString()));

        if (job.getStatus() != EncodingJob.Status.FAILED && job.getStatus() != EncodingJob.Status.CANCELLED) {
            throw new BadRequestException("Only FAILED or CANCELLED jobs can be retried");
        }

        job.setStatus(EncodingJob.Status.QUEUED);
        job.setProgress(0);
        job.setCurrentStage(null);
        job.setErrorMessage(null);
        job.setStartedAt(null);
        job.setCompletedAt(null);
        jobRepository.save(job);

        videoRepository.findById(job.getVideoId()).ifPresent(v -> {
            v.setStatus(Video.Status.PENDING);
            videoRepository.save(v);
        });

        return job;
    }

    // Recover stuck RUNNING jobs on startup
    @Scheduled(fixedDelay = 300000, initialDelay = 30000)
    @Transactional
    public void recoverStuckJobs() {
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(60);
        List<EncodingJob> stuck = jobRepository.findStuckRunningJobs(cutoff);
        for (EncodingJob job : stuck) {
            log.warn("Recovering stuck job id={}", job.getId());
            handleFailure(job, "Job was stuck in RUNNING state and has been recovered");
        }
    }

    private void handleFailure(EncodingJob job, String errorMessage) {
        job.setRetryCount(job.getRetryCount() + 1);
        job.setErrorMessage(errorMessage);

        if (job.getRetryCount() <= job.getMaxRetries()) {
            log.info("Scheduling retry {}/{} for job id={}", job.getRetryCount(), job.getMaxRetries(), job.getId());
            job.setStatus(EncodingJob.Status.QUEUED);
            job.setProgress(0);
            job.setCurrentStage("Queued for retry " + job.getRetryCount());
            job.setStartedAt(null);
        } else {
            log.warn("Job id={} exceeded max retries ({}), marking FAILED", job.getId(), job.getMaxRetries());
            job.setStatus(EncodingJob.Status.FAILED);
            job.setCompletedAt(LocalDateTime.now());

            videoRepository.findById(job.getVideoId()).ifPresent(v -> {
                v.setStatus(Video.Status.FAILED);
                videoRepository.save(v);
            });

            notifyFailure(job, errorMessage);
        }
        jobRepository.save(job);
    }

    private void notifySuccess(EncodingJob job) {
        try {
            videoRepository.findById(job.getVideoId()).ifPresent(video -> {
                userRepository.findById(video.getUserId()).ifPresent(user ->
                        emailService.sendEncodingComplete(user, video));
            });
        } catch (Exception e) {
            log.error("Failed to send success email for jobId={}", job.getId(), e);
        }
    }

    private void notifyFailure(EncodingJob job, String error) {
        try {
            videoRepository.findById(job.getVideoId()).ifPresent(video -> {
                userRepository.findById(video.getUserId()).ifPresent(user ->
                        emailService.sendEncodingFailed(user, video, error));
            });
        } catch (Exception e) {
            log.error("Failed to send failure email for jobId={}", job.getId(), e);
        }
    }
}
