package com.workbookly.book.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "ConfigVersion")
public record ConfigVersionDto(
        int version,
        Instant createdAt
) {
}
