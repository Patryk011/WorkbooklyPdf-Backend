package com.workbookly.answer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(name = "SaveAnswersRequest")
public record SaveAnswersRequest(
        @NotNull List<@Valid AnswerInput> answers
) {
    public record AnswerInput(
            @NotBlank String fieldId,
            @NotNull @Size(max = 10000) String value
    ) {
    }
}
