package com.workbookly.book.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record FieldOption(
        @NotBlank String value,
        String text,
        @Valid Box box
) {
}
