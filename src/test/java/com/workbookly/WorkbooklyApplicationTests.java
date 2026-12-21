package com.workbookly;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class WorkbooklyApplicationTests {

    @Test
    @DisplayName("Should start application context and run Flyway migrations")
    void contextLoads() {
    }
}
