package com.workbookly.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "RecoveryCodes")
public record RecoveryCodesResponse(List<String> codes) {
}
