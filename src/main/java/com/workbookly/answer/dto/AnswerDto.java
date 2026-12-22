package com.workbookly.answer.dto;

import org.jspecify.annotations.Nullable;
import com.workbookly.answer.Answer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(name = "Answer")
public record AnswerDto(
        @NotBlank String fieldId,
        @NotNull @Size(max = 10000) String value,
        @Nullable Boolean isCorrect
) {
    public static AnswerDto from(Answer answer) {
        return new AnswerDto(answer.getFieldId(), answer.getAnswerValue(), answer.getIsCorrect());
    }
}
