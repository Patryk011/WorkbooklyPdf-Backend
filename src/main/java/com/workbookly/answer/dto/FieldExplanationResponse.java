package com.workbookly.answer.dto;

import org.jspecify.annotations.Nullable;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "FieldExplanation")
public record FieldExplanationResponse(
        String fieldId,
        List<String> answers,
        @Nullable String explanation
) {
}
