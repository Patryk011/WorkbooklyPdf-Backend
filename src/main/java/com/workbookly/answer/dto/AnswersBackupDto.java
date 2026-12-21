package com.workbookly.answer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;

@Schema(name = "AnswersBackup")
public record AnswersBackupDto(
        @NotNull Integer schemaVersion,
        @NotNull String bookTitle,
        @NotNull Instant exportedAt,
        @NotNull List<@Valid AnswerDto> answers,
        @NotNull List<@Valid CheckScoreDto> checks
) {
}
