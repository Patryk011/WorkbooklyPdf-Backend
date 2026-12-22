package com.workbookly.ops.dto;

import org.jspecify.annotations.Nullable;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "LatestBackup")
public record LatestBackupResponse(
        @Nullable Instant createdAt
) {
}
