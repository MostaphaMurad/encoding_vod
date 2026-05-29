-- V3: Video analytics table
CREATE TABLE IF NOT EXISTS video_analytics (
    id BIGINT NOT NULL AUTO_INCREMENT,
    video_id VARCHAR(36) NOT NULL,
    user_id BIGINT,
    ip_address VARCHAR(45),
    user_agent TEXT,
    resolution_label VARCHAR(20),
    bytes_served BIGINT,
    viewed_at DATETIME(6),
    PRIMARY KEY (id),
    INDEX idx_analytics_video_id (video_id),
    INDEX idx_analytics_user_id (user_id),
    INDEX idx_analytics_viewed_at (viewed_at),
    INDEX idx_analytics_resolution (resolution_label),
    CONSTRAINT fk_analytics_video FOREIGN KEY (video_id) REFERENCES videos(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
