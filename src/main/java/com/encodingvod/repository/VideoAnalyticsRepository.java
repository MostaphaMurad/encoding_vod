package com.encodingvod.repository;

import com.encodingvod.model.VideoAnalytics;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface VideoAnalyticsRepository extends JpaRepository<VideoAnalytics, Long> {

    long countByVideoId(String videoId);

    @Query("SELECT COALESCE(SUM(a.bytesServed), 0) FROM VideoAnalytics a WHERE a.videoId = :videoId")
    Long sumBytesServedByVideoId(String videoId);

    @Query("SELECT COALESCE(SUM(a.bytesServed), 0) FROM VideoAnalytics a")
    Long sumTotalBytesServed();

    @Query("SELECT COUNT(DISTINCT a.videoId) FROM VideoAnalytics a")
    long countDistinctVideos();
}
