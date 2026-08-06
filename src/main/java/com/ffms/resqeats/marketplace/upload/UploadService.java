package com.ffms.resqeats.marketplace.upload;

import com.ffms.resqeats.marketplace.web.ApiException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.UUID;

/**
 * Stores uploaded listing images and returns a public URL (BACKEND_ADDITIONS §2).
 * Files are written to a local directory that is served statically and without
 * authentication (see {@code WebConfig} + {@code SecurityConfig}).
 */
@Service
@Slf4j
public class UploadService {

    private static final long MAX_BYTES = 5L * 1024 * 1024; // 5 MB
    private static final Map<String, String> EXTENSION_BY_TYPE = Map.of(
            "image/jpeg", ".jpg",
            "image/jpg", ".jpg",
            "image/png", ".png",
            "image/webp", ".webp");

    private final Path root;

    public UploadService(@Value("${resqeats.upload.path:uploads/}") String uploadPath) {
        this.root = Paths.get(uploadPath).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("Could not create upload directory: " + root, e);
        }
    }

    /** Validate and persist the file; returns a public, absolute URL. */
    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.validation("A file is required.", null);
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        String extension = EXTENSION_BY_TYPE.get(contentType);
        if (extension == null) {
            throw ApiException.unsupportedMediaType();
        }
        if (file.getSize() > MAX_BYTES) {
            throw ApiException.fileTooLarge();
        }

        String filename = UUID.randomUUID().toString().replace("-", "") + extension;
        Path destination = root.resolve(filename).normalize();
        if (!destination.startsWith(root)) { // defense-in-depth against path traversal
            throw ApiException.validation("Invalid file.", null);
        }
        try {
            file.transferTo(destination);
        } catch (IOException e) {
            log.error("Failed to store upload", e);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR",
                    "Failed to store the file. Please try again.");
        }

        // e.g. http://localhost:8089/api/v1/uploads/<uuid>.jpg  (public, no auth to GET)
        return ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/uploads/")
                .path(filename)
                .toUriString();
    }
}
