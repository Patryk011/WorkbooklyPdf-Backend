package com.workbookly.auth;

import com.workbookly.user.AppUser;
import com.workbookly.user.Role;

import java.util.UUID;

public record AuthenticatedUser(
        UUID id,
        String username,
        Role role,
        boolean totpEnabled,
        boolean fullyAuthenticated,
        String sessionIdHash
) {
    public boolean isTotpSetupRequired() {
        return role == Role.ADMIN && !totpEnabled;
    }

    public static AuthenticatedUser from(AppUser user, boolean fullyAuthenticated, String sessionIdHash) {
        return new AuthenticatedUser(
                user.getId(),
                user.getUsername(),
                user.getRole(),
                user.isTotpEnabled(),
                fullyAuthenticated,
                sessionIdHash
        );
    }
}
