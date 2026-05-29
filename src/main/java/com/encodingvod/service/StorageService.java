package com.encodingvod.service;

import com.encodingvod.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FileUtils;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Service
@RequiredArgsConstructor
@Slf4j
public class StorageService {

    private final AppProperties appProperties;

    public void init() {
        try {
            Files.createDirectories(getStorageRoot());
            Files.createDirectories(getUploadDir());
            log.info("Storage initialized: storage={}, uploads={}", getStorageRoot(), getUploadDir());
        } catch (IOException e) {
            throw new RuntimeException("Could not initialize storage directories", e);
        }
    }

    public Path getStorageRoot() {
        return Paths.get(appProperties.getStorage().getRootDir()).toAbsolutePath().normalize();
    }

    public Path getUploadDir() {
        return Paths.get(appProperties.getStorage().getUploadDir()).toAbsolutePath().normalize();
    }

    public Path getVideoDir(String videoId) {
        return getStorageRoot().resolve(videoId);
    }

    public Path getRenditionDir(String videoId, String label) {
        return getVideoDir(videoId).resolve(label);
    }

    public void createVideoDirectories(String videoId, String... labels) throws IOException {
        Files.createDirectories(getVideoDir(videoId));
        for (String label : labels) {
            Files.createDirectories(getRenditionDir(videoId, label));
        }
    }

    public void deleteVideoDirectory(String videoId) {
        try {
            Path videoDir = getVideoDir(videoId);
            if (Files.exists(videoDir)) {
                FileUtils.deleteDirectory(videoDir.toFile());
                log.info("Deleted video directory: {}", videoDir);
            }
        } catch (IOException e) {
            log.error("Failed to delete video directory for videoId={}", videoId, e);
        }
    }

    public void deleteFile(String filePath) {
        if (filePath == null) return;
        try {
            Path path = Paths.get(filePath);
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.error("Failed to delete file: {}", filePath, e);
        }
    }

    public long calculateDirectorySize(String dirPath) {
        try {
            Path path = Paths.get(dirPath);
            if (!Files.exists(path)) return 0L;
            return Files.walk(path)
                    .filter(Files::isRegularFile)
                    .mapToLong(p -> {
                        try { return Files.size(p); }
                        catch (IOException e) { return 0L; }
                    }).sum();
        } catch (IOException e) {
            return 0L;
        }
    }

    public long calculateTotalStorageUsed() {
        return calculateDirectorySize(getStorageRoot().toString());
    }

    public String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        String pre = "KMGTPE".charAt(exp - 1) + "B";
        return String.format("%.1f %s", bytes / Math.pow(1024, exp), pre);
    }
}
