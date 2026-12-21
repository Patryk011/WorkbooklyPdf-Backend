package com.workbookly.storage;

import com.workbookly.common.ApiException;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

@Service
public class LocalDiskStorage implements FileStorage {

    private final Path rootDir;

    public LocalDiskStorage(StorageProperties properties) {
        this.rootDir = properties.rootDir().toAbsolutePath().normalize();
    }

    @Override
    public void store(String storageKey, InputStream content) {
        Path target = resolveSafe(storageKey);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(content, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to write file to local storage: " + storageKey, ex);
        }
    }

    @Override
    public StoredFile load(String storageKey) {
        Path target = resolveSafe(storageKey);
        if (!Files.isRegularFile(target)) {
            throw ApiException.notFound("File not found");
        }
        try {
            long size = Files.size(target);
            String contentType = resolveContentType(target.getFileName().toString());
            return new StoredFile(new FileSystemResource(target), size, contentType);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to read file metadata: " + storageKey, ex);
        }
    }

    @Override
    public boolean deleteIfExists(String storageKey) {
        Path target = resolveSafe(storageKey);
        try {
            return Files.deleteIfExists(target);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to delete file: " + storageKey, ex);
        }
    }

    @Override
    public boolean exists(String storageKey) {
        Path target = resolveSafe(storageKey);
        return Files.isRegularFile(target);
    }

    private Path resolveSafe(String storageKey) {
        if (storageKey == null || storageKey.isBlank() || storageKey.contains("..")) {
            throw ApiException.validation("Invalid storage key");
        }
        Path resolved = rootDir.resolve(storageKey).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw ApiException.validation("Storage key escapes root directory");
        }
        return resolved;
    }

    private String resolveContentType(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) {
            return "application/pdf";
        }
        if (lower.endsWith(".mp3")) {
            return "audio/mpeg";
        }
        if (lower.endsWith(".mp4")) {
            return "video/mp4";
        }
        if (lower.endsWith(".m4a")) {
            return "audio/mp4";
        }
        if (lower.endsWith(".ogg")) {
            return "audio/ogg";
        }
        if (lower.endsWith(".webm")) {
            return "video/webm";
        }
        return "application/octet-stream";
    }
}
