package com.workbookly.user.dto;

import com.workbookly.user.AppUser;
import com.workbookly.user.Role;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.UUID;

@Schema(name = "User")
public record UserResponse(
        UUID id,
        String username,
        Role role,
        boolean totpEnabled,
        Instant lastLoginAt,
        Instant lockedUntil
) {
    public static UserResponse from(AppUser user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getRole(),
                user.isTotpEnabled(),
                user.getLastLoginAt(),
                user.getLockedUntil()
        );
    }
}
