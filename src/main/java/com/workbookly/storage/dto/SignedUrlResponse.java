package com.workbookly.storage.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "SignedUrl")
public record SignedUrlResponse(
        String url,
        Instant expiresAt
) {
}
