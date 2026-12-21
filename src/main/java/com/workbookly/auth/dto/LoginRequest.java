package com.workbookly.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @NotBlank @Size(min = 1, max = 64) String username,
        @NotBlank @Size(min = 1, max = 256) String password
) {
}
