package com.workbookly.auth;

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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Authentication, CSRF, and TOTP flow")
class AuthIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserService userService;

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private TotpService totpService;

    @Autowired
    private LoginRateLimiter rateLimiter;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private Clock clock;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        rateLimiter.reset();
    }

    @Test
    @DisplayName("GET /api/me should return 401 UNAUTHENTICATED and set XSRF-TOKEN cookie")
    void shouldReturn401AndSetCsrfCookieWhenUnauthenticated() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
                .andExpect(header().string("Cache-Control", "private, no-store"))
                .andReturn();

        Cookie xsrf = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrf).isNotNull();
        assertThat(xsrf.getValue()).isNotBlank();
    }

    @Test
    @DisplayName("Should reject state-changing POST without CSRF token")
    void shouldRejectPostWithoutCsrf() throws Exception {
        mockMvc.perform(post("/api/auth/demo"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("Should complete demo login, read /api/me, and logout")
    void shouldCompleteDemoLoginAndLogout() throws Exception {
        Cookie xsrf = fetchCsrfCookie();

        MvcResult loginResult = mockMvc.perform(post("/api/auth/demo")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent())
                .andReturn();

        Cookie sessionCookie = extractCookie(loginResult, "WB_SESSION");
        assertThat(sessionCookie).isNotNull();

        mockMvc.perform(get("/api/me").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("demo"))
                .andExpect(jsonPath("$.role").value("DEMO"))
                .andExpect(jsonPath("$.totpEnabled").value(false))
                .andExpect(jsonPath("$.totpSetupRequired").value(false));

        mockMvc.perform(post("/api/auth/logout")
                        .cookie(sessionCookie, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/me").cookie(sessionCookie))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Should sign in the default user from the configuration without TOTP")
    void shouldLoginDefaultUserWithoutTotp() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"default01\",\"password\":\"default01\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totpRequired").value(false))
                .andReturn();

        mockMvc.perform(get("/api/me").cookie(extractCookie(loginResult, "WB_SESSION")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.totpSetupRequired").value(false));
    }

    @Test
    @DisplayName("Should keep the CSRF token on signed-in requests, so parallel writes do not fail")
    void shouldKeepCsrfTokenWhenSignedIn() throws Exception {
        Cookie xsrf = fetchCsrfCookie();
        MvcResult loginResult = mockMvc.perform(post("/api/auth/demo")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent())
                .andReturn();

        mockMvc.perform(get("/api/me").cookie(extractCookie(loginResult, "WB_SESSION"), xsrf))
                .andExpect(status().isOk())
                .andExpect(cookie().doesNotExist("XSRF-TOKEN"));
    }

    @Test
    @DisplayName("Should enforce two-step TOTP login, replay protection, and recovery codes")
    void shouldSupportFullTotpEnrollmentAndTwoStepLogin() throws Exception {
        String username = "totp_user_" + UUID.randomUUID().toString().substring(0, 8);
        String password = "StrongPassword1234!";
        userService.createUser(new CreateUserRequest(username, password, Role.USER));

        Cookie xsrf = fetchCsrfCookie();
        MvcResult firstLogin = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totpRequired").value(false))
                .andReturn();
        Cookie session = extractCookie(firstLogin, "WB_SESSION");

        MvcResult setupResult = mockMvc.perform(post("/api/me/totp/setup")
                        .cookie(session, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.secret").isNotEmpty())
                .andExpect(jsonPath("$.qrCode").isNotEmpty())
                .andReturn();
        JsonNode setupJson = jsonMapper.readTree(setupResult.getResponse().getContentAsString());
        String secret = setupJson.get("secret").asString();
        assertThat(setupJson.get("qrCode").asString()).startsWith("data:image/svg+xml;base64,");

        long step = Instant.now(clock).getEpochSecond() / 30L;
        String confirmCode = totpService.generateCodeForTimeStep(secret, step);
        MvcResult confirmResult = mockMvc.perform(post("/api/me/totp/confirm")
                        .cookie(session, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + confirmCode + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode codesNode = jsonMapper.readTree(confirmResult.getResponse().getContentAsString()).get("codes");
        List<String> recoveryCodes = new ArrayList<>();
        codesNode.forEach(n -> recoveryCodes.add(n.asString()));
        assertThat(recoveryCodes).hasSize(10);

        MvcResult step1 = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totpRequired").value(true))
                .andReturn();
        Cookie pendingSession = extractCookie(step1, "WB_SESSION");

        mockMvc.perform(get("/api/me").cookie(pendingSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/auth/totp")
                        .cookie(pendingSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + confirmCode + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CODE"));

        String nextStepCode = totpService.generateCodeForTimeStep(secret, step + 1);
        MvcResult step2 = mockMvc.perform(post("/api/auth/totp")
                        .cookie(pendingSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + nextStepCode + "\"}"))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie fullSession = extractCookie(step2, "WB_SESSION");
        assertThat(fullSession.getValue()).isNotEqualTo(pendingSession.getValue());

        mockMvc.perform(get("/api/me").cookie(fullSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totpEnabled").value(true));

        MvcResult recoveryStep1 = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totpRequired").value(true))
                .andReturn();
        Cookie recoveryPending = extractCookie(recoveryStep1, "WB_SESSION");

        String singleUseRecovery = recoveryCodes.getFirst();
        mockMvc.perform(post("/api/auth/totp")
                        .cookie(recoveryPending, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + singleUseRecovery + "\"}"))
                .andExpect(status().isNoContent());

        MvcResult reuseStep1 = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andReturn();
        Cookie reusePending = extractCookie(reuseStep1, "WB_SESSION");

        mockMvc.perform(post("/api/auth/totp")
                        .cookie(reusePending, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + singleUseRecovery + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CODE"));
    }

    @Test
    @DisplayName("Should lock account after 5 failed login attempts")
    void shouldLockAccountAfterFiveFailedAttempts() throws Exception {
        String username = "lock_user_" + UUID.randomUUID().toString().substring(0, 8);
        userService.createUser(new CreateUserRequest(username, "StrongPassword1234!", Role.USER));
        Cookie xsrf = fetchCsrfCookie();

        for (int attempt = 1; attempt <= 4; attempt++) {
            mockMvc.perform(post("/api/auth/login")
                            .cookie(xsrf)
                            .header("X-XSRF-TOKEN", xsrf.getValue())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"username\":\"" + username + "\",\"password\":\"WrongPassword123\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }

        mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"WrongPassword123\"}"))
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"))
                .andExpect(jsonPath("$.lockedUntil").isNotEmpty());

        assertThat(userRepository.findByUsername(username).orElseThrow().getLockedUntil()).isNotNull();
    }

    private Cookie fetchCsrfCookie() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/me")).andReturn();
        return result.getResponse().getCookie("XSRF-TOKEN");
    }

    private Cookie extractCookie(MvcResult result, String name) {
        List<String> setCookies = result.getResponse().getHeaders("Set-Cookie");
        for (String header : setCookies) {
            if (header.startsWith(name + "=")) {
                String value = header.substring((name + "=").length()).split(";", 2)[0];
                return new Cookie(name, value);
            }
        }
        return result.getResponse().getCookie(name);
    }
}
