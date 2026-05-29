package com.encodingvod.repository;

import com.encodingvod.model.Video;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VideoRepository extends JpaRepository<Video, String> {
    Page<Video> findByUserId(Long userId, Pageable pageable);
    Page<Video> findAllByOrderByCreatedAtDesc(Pageable pageable);
    List<Video> findByStatus(Video.Status status);
    long countByUserId(Long userId);
}
