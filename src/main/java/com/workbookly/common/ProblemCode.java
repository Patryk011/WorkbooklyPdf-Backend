package com.workbookly.common;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "ProblemCode", enumAsRef = true)
public enum ProblemCode {
    INVALID_CREDENTIALS,
    ACCOUNT_LOCKED,
    TOO_MANY_REQUESTS,
    INVALID_CODE,
    UNAUTHENTICATED,
    FORBIDDEN,
    NOT_FOUND,
    VALIDATION,
    USERNAME_TAKEN,
    NOT_CHECKED,
    VERSION_CONFLICT
}
