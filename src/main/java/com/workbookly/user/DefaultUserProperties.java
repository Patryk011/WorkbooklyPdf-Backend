package com.workbookly.user;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.default-user")
public record DefaultUserProperties(
        String username,
        String password
) {
}
