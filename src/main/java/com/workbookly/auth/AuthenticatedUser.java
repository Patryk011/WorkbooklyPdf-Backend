package com.workbookly.auth;

import com.workbookly.user.AppUser;
import com.workbookly.user.Role;

import java.util.UUID;

public record AuthenticatedUser(
        UUID id,
        String username,
        Role role,
        boolean totpEnabled,
        boolean totpSetupRequired,
        boolean fullyAuthenticated,
        String sessionIdHash
) {
    public static AuthenticatedUser from(
            AppUser user,
            boolean totpRequired,
            boolean fullyAuthenticated,
            String sessionIdHash
    ) {
        return new AuthenticatedUser(
                user.getId(),
                user.getUsername(),
                user.getRole(),
                user.isTotpEnabled(),
                totpRequired && user.isTotpSetupRequired(),
                fullyAuthenticated,
                sessionIdHash
        );
    }
}
