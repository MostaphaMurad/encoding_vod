package com.encodingvod.repository;

import com.encodingvod.model.EncodingJob;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface EncodingJobRepository extends JpaRepository<EncodingJob, Long> {

    Optional<EncodingJob> findFirstByVideoId(String videoId);

    List<EncodingJob> findByVideoId(String videoId);

    Page<EncodingJob> findByStatus(EncodingJob.Status status, Pageable pageable);

    Page<EncodingJob> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Query("SELECT j FROM EncodingJob j WHERE j.status = 'QUEUED' ORDER BY j.priority DESC, j.createdAt ASC")
    List<EncodingJob> findQueuedJobsOrderedByPriority();

    @Query("SELECT j FROM EncodingJob j WHERE j.status = 'RUNNING' AND j.startedAt < :cutoff")
    List<EncodingJob> findStuckRunningJobs(LocalDateTime cutoff);

    long countByStatus(EncodingJob.Status status);
}
