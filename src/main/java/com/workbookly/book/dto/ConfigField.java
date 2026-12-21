package com.workbookly.book.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ConfigField(
        @NotBlank String id,
        @NotNull FieldType type,
        @NotNull @Valid Box box,
        List<@Valid FieldOption> options,
        List<String> answers,
        String explanation,
        Boolean explanationNeedsReview,
        Boolean needsReview,
        Boolean caseSensitive
) {
    public ConfigField withoutSecrets() {
        return new ConfigField(
                id,
                type,
                box,
                options,
                null,
                null,
                null,
                null,
                caseSensitive
        );
    }

    public boolean checkable() {
        return type != FieldType.OPEN;
    }

    public boolean effectiveCaseSensitive() {
        return Boolean.TRUE.equals(caseSensitive);
    }
}
