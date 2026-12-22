package com.workbookly.book.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

public record ConfigUnit(
        @NotNull @Min(1) Integer number,
        @NotBlank String title,
        @NotBlank String file,
        @NotNull @Min(1) Integer pageFrom,
        @NotNull @Min(1) Integer pageTo,
        @NotNull List<@Valid ConfigExercise> exercises
) {
    public ConfigUnit withoutFieldSecrets() {
        List<ConfigExercise> strippedExercises = exercises.stream()
                .map(ConfigExercise::withoutFieldSecrets)
                .toList();
        return new ConfigUnit(number, title, file, pageFrom, pageTo, strippedExercises);
    }
}
