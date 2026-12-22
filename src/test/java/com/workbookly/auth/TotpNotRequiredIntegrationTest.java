package com.workbookly.auth;

import com.workbookly.user.AppUser;
import com.workbookly.user.AppUserRepository;
import com.workbookly.user.Role;
import com.workbookly.user.UserService;
import com.workbookly.user.dto.CreateUserRequest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "app.security.totp-required=false")
@ActiveProfiles("test")
@DisplayName("Login with 2FA turned off")
class TotpNotRequiredIntegrationTest {

    private static final String PASSWORD = "AdminStrongPassword123!";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserService userService;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private LoginRateLimiter rateLimiter;

    private MockMvc mockMvc;
    private String username;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        rateLimiter.reset();
        username = "admin_" + UUID.randomUUID().toString().substring(0, 8);
        userService.createUser(new CreateUserRequest(username, PASSWORD, Role.ADMIN));
    }

    @Test
    @DisplayName("Should let an admin without 2FA use the admin endpoints")
    void shouldNotRequireTotpSetup() throws Exception {
        assertPasswordIsEnough();
    }

    @Test
    @DisplayName("Should not ask an admin with 2FA enabled for a code")
    void shouldSkipCodeOfEnrolledAdmin() throws Exception {
        AppUser admin = userRepository.findByUsername(username).orElseThrow();
        admin.storePendingTotpSecret("secret");
        admin.activateTotp(1L);
        userRepository.save(admin);

        assertPasswordIsEnough();
    }

    private void assertPasswordIsEnough() throws Exception {
        Cookie xsrf = mockMvc.perform(get("/api/me")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        Cookie session = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totpRequired").value(false))
                .andReturn().getResponse().getCookie("WB_SESSION");

        mockMvc.perform(get("/api/me").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totpSetupRequired").value(false));
        mockMvc.perform(get("/api/admin/users").cookie(session))
                .andExpect(status().isOk());
    }
}
