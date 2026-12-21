package com.workbookly.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "TotpSetup")
public record TotpSetupResponse(
        String secret,
        String qrCode
) {
}
