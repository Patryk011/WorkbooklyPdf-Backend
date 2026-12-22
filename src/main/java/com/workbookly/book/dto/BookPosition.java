package com.workbookly.book.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record BookPosition(
        @NotNull @Min(1) Integer unitNumber,
        @NotNull @Min(1) Integer page
) {
}
