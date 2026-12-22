package com.workbookly.common;

import org.springframework.http.HttpStatus;

import java.time.Instant;

public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final ProblemCode code;
    private final Instant lockedUntil;

    public ApiException(HttpStatus status, ProblemCode code, String detail, Instant lockedUntil) {
        super(detail);
        this.status = status;
        this.code = code;
        this.lockedUntil = lockedUntil;
    }

    public ApiException(HttpStatus status, ProblemCode code, String detail) {
        this(status, code, detail, null);
    }

    public HttpStatus getStatus() {
        return status;
    }

    public ProblemCode getCode() {
        return code;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public static ApiException unauthorized(ProblemCode code, String detail) {
        return new ApiException(HttpStatus.UNAUTHORIZED, code, detail);
    }

    public static ApiException forbidden(String detail) {
        return new ApiException(HttpStatus.FORBIDDEN, ProblemCode.FORBIDDEN, detail);
    }

    public static ApiException notFound(String detail) {
        return new ApiException(HttpStatus.NOT_FOUND, ProblemCode.NOT_FOUND, detail);
    }

    public static ApiException conflict(ProblemCode code, String detail) {
        return new ApiException(HttpStatus.CONFLICT, code, detail);
    }

    public static ApiException validation(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, ProblemCode.VALIDATION, detail);
    }

    public static ApiException badRequest(ProblemCode code, String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, detail);
    }

    public static ApiException accountLocked(Instant lockedUntil) {
        return new ApiException(
                HttpStatus.LOCKED,
                ProblemCode.ACCOUNT_LOCKED,
                "Account is temporarily locked due to too many failed attempts",
                lockedUntil
        );
    }

    public static ApiException tooManyRequests(String detail) {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, ProblemCode.TOO_MANY_REQUESTS, detail);
    }
}
