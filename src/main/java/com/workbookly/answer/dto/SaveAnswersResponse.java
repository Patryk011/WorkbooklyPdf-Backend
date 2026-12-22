package com.workbookly.answer.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(name = "SaveAnswersResponse")
public record SaveAnswersResponse(
        Instant savedAt
) {
}
