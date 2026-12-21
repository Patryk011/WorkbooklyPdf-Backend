package com.workbookly.auth.dto;

import com.workbookly.auth.AuthenticatedUser;
import com.workbookly.user.Role;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(name = "Me")
public record MeResponse(
        UUID id,
        String username,
        Role role,
        boolean totpEnabled,
        boolean totpSetupRequired
) {
    public static MeResponse from(AuthenticatedUser user) {
        return new MeResponse(
                user.id(),
                user.username(),
                user.role(),
                user.totpEnabled(),
                user.isTotpSetupRequired()
        );
    }
}
