package com.workbookly.common;

import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.time.Instant;
import java.util.stream.Collectors;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ProblemDetail> handleApiException(ApiException ex) {
        if (ex.getStatus().is5xxServerError()) {
            log.atError()
                    .addKeyValue("code", ex.getCode().name())
                    .addKeyValue("status", ex.getStatus().value())
                    .setCause(ex)
                    .log("Server API error");
        } else {
            log.atWarn()
                    .addKeyValue("code", ex.getCode().name())
                    .addKeyValue("status", ex.getStatus().value())
                    .log("Client API error: {}", ex.getMessage());
        }
        return problemResponse(ex.getStatus(), ex.getCode(), ex.getMessage(), ex.getLockedUntil());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException ex) {
        String detail = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return problemResponse(HttpStatus.BAD_REQUEST, ProblemCode.VALIDATION, detail, null);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException ex) {
        String detail = ex.getConstraintViolations().stream()
                .map(v -> v.getPropertyPath() + ": " + v.getMessage())
                .collect(Collectors.joining("; "));
        return problemResponse(HttpStatus.BAD_REQUEST, ProblemCode.VALIDATION, detail, null);
    }

    @ExceptionHandler({
            HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class,
            MissingServletRequestPartException.class,
            MaxUploadSizeExceededException.class
    })
    public ResponseEntity<ProblemDetail> handleMalformedRequest(Exception ex) {
        return problemResponse(HttpStatus.BAD_REQUEST, ProblemCode.VALIDATION, "Invalid request payload", null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex) {
        return problemResponse(HttpStatus.FORBIDDEN, ProblemCode.FORBIDDEN, "Access denied", null);
    }

    @ExceptionHandler(Exception.class)
    @ApiResponse(
            responseCode = "default",
            description = "RFC 9457 problem",
            content = @Content(
                    mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemResponse.class)
            )
    )
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.atError()
                .addKeyValue("path", request.getRequestURI())
                .addKeyValue("method", request.getMethod())
                .setCause(ex)
                .log("Unhandled exception");
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "An unexpected error occurred"
        );
        problem.setTitle(HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase());
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(problem);
    }

    public static ProblemDetail buildProblemDetail(
            HttpStatus status,
            ProblemCode code,
            String detail,
            Instant lockedUntil
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        if (code != null) {
            problem.setProperty("code", code.name());
        }
        if (lockedUntil != null) {
            problem.setProperty("lockedUntil", lockedUntil.toString());
        }
        return problem;
    }

    private ResponseEntity<ProblemDetail> problemResponse(
            HttpStatus status,
            ProblemCode code,
            String detail,
            Instant lockedUntil
    ) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(buildProblemDetail(status, code, detail, lockedUntil));
    }
}
