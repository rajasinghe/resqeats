package com.ffms.resqeats.marketplace.upload;

/**
 * Response for POST /uploads (BACKEND_ADDITIONS §2): {@code { "url": "..." }}.
 */
public record UploadResponse(String url) {
}
