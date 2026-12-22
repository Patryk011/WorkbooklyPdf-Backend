package com.workbookly.answer;

import com.workbookly.answer.dto.AnswersBackupDto;
import com.workbookly.auth.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/books/{bookId}")
@Tag(name = "books")
public class BookBackupController {

    private final AnswerService answerService;

    public BookBackupController(AnswerService answerService) {
        this.answerService = answerService;
    }

    @GetMapping("/export")
    @Operation(operationId = "exportAnswers")
    public ResponseEntity<AnswersBackupDto> exportAnswers(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID bookId
    ) {
        return ResponseEntity.ok(answerService.exportAnswers(currentUser, bookId));
    }

    @PostMapping("/import")
    @Operation(operationId = "importAnswers")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> importAnswers(
            @AuthenticationPrincipal AuthenticatedUser currentUser,
            @PathVariable UUID bookId,
            @Valid @RequestBody AnswersBackupDto backup
    ) {
        answerService.importAnswers(currentUser, bookId, backup);
        return ResponseEntity.noContent().build();
    }
}
