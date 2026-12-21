package com.workbookly.answer.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(name = "UnitAnswers")
public record UnitAnswersResponse(
        List<AnswerDto> answers,
        List<ExerciseCheckResponse> checks
) {
}
