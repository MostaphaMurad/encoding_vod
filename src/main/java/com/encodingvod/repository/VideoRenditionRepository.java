package com.encodingvod.repository;

import com.encodingvod.model.VideoRendition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VideoRenditionRepository extends JpaRepository<VideoRendition, Long> {
    List<VideoRendition> findByVideoId(String videoId);
    Optional<VideoRendition> findByVideoIdAndLabel(String videoId, String label);

    @Query("SELECT COALESCE(SUM(r.sizeBytes), 0) FROM VideoRendition r WHERE r.videoId = :videoId")
    Long sumSizeBytesByVideoId(String videoId);
}
