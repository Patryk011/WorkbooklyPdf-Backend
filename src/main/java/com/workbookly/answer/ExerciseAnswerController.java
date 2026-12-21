package com.workbookly.answer;

import com.workbookly.answer.dto.ExerciseCheckResponse;
import com.workbookly.answer.dto.FieldExplanationResponse;
import com.workbookly.answer.dto.SaveAnswersRequest;
import com.workbookly.answer.dto.SaveAnswersResponse;
import com.workbookly.answer.dto.UnitAnswersResponse;
import com.workbookly.auth.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/books/{bookId}")
@Tag(name = "exercises")
@Validated
public class ExerciseAnswerController {

    private final AnswerService answerService;

    public ExerciseAnswerController(AnswerService answerService) {
        this.answerService = answerService;
    }

    @GetMapping("/answers")
    @Operation(operationId = "getAnswers")
    public ResponseEntity<UnitAnswersResponse> getAnswers(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID bookId,
            @RequestParam("unit") @Min(1) int unit
    ) {
        return ResponseEntity.ok(answerService.getUnitAnswers(currentUser, bookId, unit));
    }

    @PutMapping("/answers")
    @Operation(operationId = "saveAnswers")
    public ResponseEntity<SaveAnswersResponse> saveAnswers(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID bookId,
            @Valid @RequestBody SaveAnswersRequest request
    ) {
        return ResponseEntity.ok(answerService.saveAnswers(currentUser, bookId, request));
    }

    @PostMapping("/exercises/{exerciseId}/check")
    @Operation(operationId = "checkExercise")
    public ResponseEntity<ExerciseCheckResponse> checkExercise(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID bookId,
            @PathVariable String exerciseId
    ) {
        return ResponseEntity.ok(answerService.checkExercise(currentUser, bookId, exerciseId));
    }

    @GetMapping("/exercises/{exerciseId}/explanations")
    @Operation(operationId = "getExplanations")
    public ResponseEntity<List<FieldExplanationResponse>> getExplanations(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID bookId,
            @PathVariable String exerciseId
    ) {
        return ResponseEntity.ok(answerService.getExplanations(currentUser, bookId, exerciseId));
    }
}
