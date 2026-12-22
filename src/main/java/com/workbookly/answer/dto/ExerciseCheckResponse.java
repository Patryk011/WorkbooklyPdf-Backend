package com.workbookly.answer.dto;

import org.jspecify.annotations.Nullable;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(name = "ExerciseCheck")
public record ExerciseCheckResponse(
        String exerciseId,
        int score,
        int maxScore,
        Instant checkedAt,
        @Nullable CheckScoreDto previous,
        List<AnswerDto> results
) {
}
