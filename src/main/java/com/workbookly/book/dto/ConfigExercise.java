package com.workbookly.book.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ConfigExercise(
        @NotBlank String id,
        @NotNull @Min(1) Integer page,
        @DecimalMin("0.0") @DecimalMax("1.0") Double y,
        @NotBlank String label,
        @NotNull String instruction,
        String explanation,
        Boolean explanationNeedsReview,
        List<String> mediaIds,
        @NotNull List<@Valid ConfigField> fields
) {
    public ConfigExercise withoutFieldSecrets() {
        List<ConfigField> strippedFields = fields.stream()
                .map(ConfigField::withoutSecrets)
                .toList();
        return new ConfigExercise(
                id,
                page,
                y,
                label,
                instruction,
                explanation,
                null,
                mediaIds,
                strippedFields
        );
    }
}
