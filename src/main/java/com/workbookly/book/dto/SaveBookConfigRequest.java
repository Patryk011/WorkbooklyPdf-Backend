package com.workbookly.book.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record SaveBookConfigRequest(
        @NotNull @Min(1) Integer baseVersion,
        @NotNull @Valid BookConfig config
) {
}
