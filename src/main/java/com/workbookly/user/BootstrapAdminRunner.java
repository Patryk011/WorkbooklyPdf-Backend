package com.workbookly.user;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(1)
public class BootstrapAdminRunner implements ApplicationRunner {

    private final UserService userService;
    private final AdminProperties adminProperties;
    private final DefaultUserProperties defaultUserProperties;

    public BootstrapAdminRunner(
            UserService userService,
            AdminProperties adminProperties,
            DefaultUserProperties defaultUserProperties
    ) {
        this.userService = userService;
        this.adminProperties = adminProperties;
        this.defaultUserProperties = defaultUserProperties;
    }

    @Override
    public void run(ApplicationArguments args) {
        userService.ensureDemoUser();
        userService.bootstrapAdminIfConfigured(adminProperties);
        userService.createDefaultUserIfConfigured(defaultUserProperties);
    }
}
