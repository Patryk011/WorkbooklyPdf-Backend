package com.workbookly.user;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Role", enumAsRef = true)
public enum Role {
    ADMIN,
    USER,
    DEMO
}
