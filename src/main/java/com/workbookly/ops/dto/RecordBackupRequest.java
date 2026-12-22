package com.workbookly.ops.dto;

import java.time.Instant;

public record RecordBackupRequest(
        Instant createdAt
) {
}
