package com.encodingvod.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Jwt jwt = new Jwt();
    private Storage storage = new Storage();
    private Encoding encoding = new Encoding();
    private String fromEmail = "noreply@encodingvod.com";
    private String baseUrl = "http://localhost:8080";

    @Data
    public static class Jwt {
        private String secret;
        private long expirationMs = 86400000L;
    }

    @Data
    public static class Storage {
        private String rootDir = "./storage";
        private String uploadDir = "./uploads";
    }

    @Data
    public static class Encoding {
        private int workers = 2;
        private String ffmpegPath = "ffmpeg";
        private String ffprobePath = "ffprobe";
        private boolean deleteSourceAfterEncoding = false;
        private int segmentDuration = 6;
        private int maxRetries = 3;
    }
}
