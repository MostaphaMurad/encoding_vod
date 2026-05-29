-- V2: Encoding jobs and renditions tables
CREATE TABLE IF NOT EXISTS encoding_jobs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    video_id VARCHAR(36) NOT NULL,
    status ENUM('QUEUED', 'RUNNING', 'COMPLETED', 'FAILED', 'CANCELLED') NOT NULL DEFAULT 'QUEUED',
    priority INT NOT NULL DEFAULT 0,
    progress INT NOT NULL DEFAULT 0,
    current_stage VARCHAR(100),
    error_message TEXT,
    retry_count INT NOT NULL DEFAULT 0,
    max_retries INT NOT NULL DEFAULT 3,
    started_at DATETIME(6),
    completed_at DATETIME(6),
    created_at DATETIME(6),
    PRIMARY KEY (id),
    INDEX idx_jobs_video_id (video_id),
    INDEX idx_jobs_status (status),
    INDEX idx_jobs_priority_created (priority DESC, created_at ASC),
    CONSTRAINT fk_jobs_video FOREIGN KEY (video_id) REFERENCES videos(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS video_renditions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    video_id VARCHAR(36) NOT NULL,
    label VARCHAR(20) NOT NULL,
    width INT NOT NULL,
    height INT NOT NULL,
    bitrate_kbps INT NOT NULL,
    audio_bitrate_kbps INT NOT NULL,
    output_dir TEXT,
    playlist_path TEXT,
    size_bytes BIGINT,
    status ENUM('PENDING', 'ENCODING', 'DONE', 'FAILED') NOT NULL DEFAULT 'PENDING',
    PRIMARY KEY (id),
    INDEX idx_renditions_video_id (video_id),
    INDEX idx_renditions_label (label),
    CONSTRAINT fk_renditions_video FOREIGN KEY (video_id) REFERENCES videos(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
