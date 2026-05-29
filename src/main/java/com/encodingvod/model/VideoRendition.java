package com.encodingvod.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "video_renditions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VideoRendition {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "video_id", nullable = false, length = 36)
    private String videoId;

    @Column(nullable = false, length = 20)
    private String label;

    @Column(nullable = false)
    private Integer width;

    @Column(nullable = false)
    private Integer height;

    @Column(name = "bitrate_kbps", nullable = false)
    private Integer bitrateKbps;

    @Column(name = "audio_bitrate_kbps", nullable = false)
    private Integer audioBitrateKbps;

    @Column(name = "output_dir", columnDefinition = "TEXT")
    private String outputDir;

    @Column(name = "playlist_path", columnDefinition = "TEXT")
    private String playlistPath;

    @Column(name = "size_bytes")
    private Long sizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private Status status = Status.PENDING;

    public enum Status {
        PENDING, ENCODING, DONE, FAILED
    }
}
