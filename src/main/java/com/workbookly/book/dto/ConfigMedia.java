package com.workbookly.book.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record ConfigMedia(
        @NotBlank String id,
        @NotBlank @Pattern(regexp = "^(audio|video)$") @Schema(allowableValues = {"audio", "video"}) String type,
        @NotBlank String label,
        @NotBlank String file
) {
}
