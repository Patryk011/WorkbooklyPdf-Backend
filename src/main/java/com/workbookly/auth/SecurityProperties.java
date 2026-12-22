package com.workbookly.auth;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.security")
@Validated
public record SecurityProperties(
        @NotBlank String cookieName,
        boolean cookieSecure,
        @Min(1) int sessionTtlDays,
        @DefaultValue("true") boolean totpRequired,
        String totpEncryptionKey,
        String signedUrlSecret,
        @NotBlank String totpIssuer,
        @Min(1) int maxFailedAttempts,
        @Min(1) int lockoutMinutes,
        @Min(1) int rateLimitPerMinute,
        String cronToken
) {
}
