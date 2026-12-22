package com.workbookly.ops.dto;

public record CleanupSummaryResponse(
        int processed,
        int deleted,
        int failed
) {
}
