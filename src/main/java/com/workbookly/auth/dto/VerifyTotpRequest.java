package com.workbookly.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record VerifyTotpRequest(
        @NotBlank @Size(min = 6, max = 9) String code
) {
}
