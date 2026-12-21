package com.workbookly.book.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

public record Box(
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") Double x,
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") Double y,
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") Double w,
        @NotNull @DecimalMin("0.0") @DecimalMax("1.0") Double h
) {
}
