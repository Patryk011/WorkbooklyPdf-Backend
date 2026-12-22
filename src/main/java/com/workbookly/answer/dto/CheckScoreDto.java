package com.workbookly.answer.dto;

import com.workbookly.answer.ExerciseCheckEntity;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

@Schema(name = "CheckScore")
public record CheckScoreDto(
        @NotBlank String exerciseId,
        @Min(0) int score,
        @Min(0) int maxScore,
        @NotNull Instant checkedAt
) {
    public static CheckScoreDto from(ExerciseCheckEntity entity) {
        return new CheckScoreDto(
                entity.getExerciseId(),
                entity.getScore(),
                entity.getMaxScore(),
                entity.getCheckedAt()
        );
    }
}
