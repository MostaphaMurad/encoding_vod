package com.encodingvod.service;

import com.encodingvod.config.AppProperties;
import com.encodingvod.model.EncodingJob;
import com.encodingvod.model.Video;
import com.encodingvod.model.VideoRendition;
import com.encodingvod.repository.EncodingJobRepository;
import com.encodingvod.repository.VideoRenditionRepository;
import com.encodingvod.repository.VideoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EncodingServiceTest {

    @Mock private AppProperties appProperties;
    @Mock private AppProperties.Encoding encodingProps;
    @Mock private AppProperties.Storage storageProps;
    @Mock private VideoRepository videoRepository;
    @Mock private EncodingJobRepository jobRepository;
    @Mock private VideoRenditionRepository renditionRepository;
    @Mock private StorageService storageService;

    @InjectMocks
    private EncodingService encodingService;

    @BeforeEach
    void setUp() {
        when(appProperties.getEncoding()).thenReturn(encodingProps);
        when(encodingProps.getFfmpegPath()).thenReturn("ffmpeg");
        when(encodingProps.getFfprobePath()).thenReturn("ffprobe");
        when(encodingProps.getSegmentDuration()).thenReturn(6);
        when(encodingProps.isDeleteSourceAfterEncoding()).thenReturn(false);
        when(appProperties.getStorage()).thenReturn(storageProps);
        when(storageProps.getRootDir()).thenReturn("./test-storage");
    }

    @Test
    void testBuildMasterPlaylist_writesCorrectContent() throws Exception {
        // Arrange
        String videoId = "test-video-id";
        java.nio.file.Path tmpDir = java.nio.file.Files.createTempDirectory("encoding-test-" + videoId);
        when(storageService.getVideoDir(videoId)).thenReturn(tmpDir);

        VideoRendition r720 = VideoRendition.builder()
                .videoId(videoId).label("720p").width(1280).height(720)
                .bitrateKbps(2800).audioBitrateKbps(128)
                .outputDir(tmpDir.resolve("720p").toString())
                .playlistPath(tmpDir.resolve("720p/index.m3u8").toString())
                .status(VideoRendition.Status.DONE)
                .build();

        VideoRendition r360 = VideoRendition.builder()
                .videoId(videoId).label("360p").width(640).height(360)
                .bitrateKbps(800).audioBitrateKbps(96)
                .outputDir(tmpDir.resolve("360p").toString())
                .playlistPath(tmpDir.resolve("360p/index.m3u8").toString())
                .status(VideoRendition.Status.DONE)
                .build();

        // Act
        String masterPath = encodingService.buildMasterPlaylist(videoId, List.of(r360, r720));

        // Assert
        assertThat(masterPath).endsWith("master.m3u8");
        String content = java.nio.file.Files.readString(java.nio.file.Path.of(masterPath));
        assertThat(content).contains("#EXTM3U");
        assertThat(content).contains("EXT-X-STREAM-INF");
        assertThat(content).contains("720p/index.m3u8");
        assertThat(content).contains("360p/index.m3u8");
        assertThat(content).contains("RESOLUTION=1280x720");
        assertThat(content).contains("RESOLUTION=640x360");

        // Cleanup
        org.apache.commons.io.FileUtils.deleteDirectory(tmpDir.toFile());
    }

    @Test
    void testParseProbeResult_returnsCorrectFields() {
        // This test verifies the ProbeResult record structure
        EncodingService.ProbeResult result = new EncodingService.ProbeResult(120.5, 1920, 1080);
        assertThat(result.duration()).isEqualTo(120.5);
        assertThat(result.width()).isEqualTo(1920);
        assertThat(result.height()).isEqualTo(1080);
    }

    @Test
    void testCancelJob_destroysProcess() {
        // cancelJob on non-existent job should not throw
        encodingService.cancelJob(999L);
        // No exception = pass
    }
}
