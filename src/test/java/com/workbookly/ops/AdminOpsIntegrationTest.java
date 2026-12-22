package com.workbookly.ops;

import com.workbookly.auth.LoginRateLimiter;
import com.workbookly.auth.TotpService;
import com.workbookly.storage.FileStorage;
import com.workbookly.storage.PendingFileDeletion;
import com.workbookly.storage.PendingFileDeletionRepository;
import com.workbookly.storage.StorageProperties;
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

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Admin user management, backups, health, internal cron endpoints, and OpenAPI contract")
class AdminOpsIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserService userService;

    @Autowired
    private TotpService totpService;

    @Autowired
    private LoginRateLimiter rateLimiter;

    @Autowired
    private BackupRecordRepository backupRecordRepository;

    @Autowired
    private PendingFileDeletionRepository pendingDeletionRepository;

    @Autowired
    private FileStorage fileStorage;

    @Autowired
    private StorageProperties storageProperties;

    @Autowired
    private ScheduledMaintenanceJob scheduledMaintenanceJob;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private Clock clock;

    private MockMvc mockMvc;
    private Cookie xsrf;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        rateLimiter.reset();
        xsrf = mockMvc.perform(get("/api/me")).andReturn().getResponse().getCookie("XSRF-TOKEN");
    }

    @Test
    @DisplayName("GET /actuator/health should report UP without authentication")
    void shouldReturnUpOnHealthEndpoint() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    @DisplayName("Should block ADMIN without 2FA from /api/admin/users, unlock after TOTP confirm, and forbid USER/DEMO")
    void shouldEnforceAdminTotpAndRoleOnAdminUsers() throws Exception {
        String adminUsername = "admin_" + UUID.randomUUID().toString().substring(0, 8);
        String adminPassword = "AdminStrongPassword123!";
        userService.createUser(new CreateUserRequest(adminUsername, adminPassword, Role.ADMIN));

        Cookie adminSession = loginPasswordOnly(adminUsername, adminPassword);

        mockMvc.perform(get("/api/me").cookie(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.totpSetupRequired").value(true));

        mockMvc.perform(get("/api/admin/users").cookie(adminSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        MvcResult setupResult = mockMvc.perform(post("/api/me/totp/setup")
                        .cookie(adminSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andReturn();
        String secret = jsonMapper.readTree(setupResult.getResponse().getContentAsString()).get("secret").asString();
        long step = Instant.now(clock).getEpochSecond() / 30L;
        String code = totpService.generateCodeForTimeStep(secret, step);

        mockMvc.perform(post("/api/me/totp/confirm")
                        .cookie(adminSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"" + code + "\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/users").cookie(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].username").isNotEmpty());

        String createdUsername = "learner_" + UUID.randomUUID().toString().substring(0, 8);
        mockMvc.perform(post("/api/admin/users")
                        .cookie(adminSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "password": "LearnerPassword1234!",
                                  "role": "USER"
                                }
                                """.formatted(createdUsername)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(createdUsername))
                .andExpect(jsonPath("$.role").value("USER"));

        mockMvc.perform(post("/api/admin/users")
                        .cookie(adminSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "username": "%s",
                                  "password": "LearnerPassword1234!",
                                  "role": "USER"
                                }
                                """.formatted(createdUsername)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USERNAME_TAKEN"));

        Cookie regularUserSession = loginPasswordOnly(createdUsername, "LearnerPassword1234!");
        mockMvc.perform(get("/api/admin/users").cookie(regularUserSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("Should protect internal endpoints with cron token, read *.dump file or DB latest backup, and clean up pending file deletions")
    void shouldHandleBackupsAndInternalCronEndpoints() throws Exception {
        backupRecordRepository.deleteAll();
        pendingDeletionRepository.deleteAll();
        Path backupsDir = storageProperties.backupsDir().toAbsolutePath().normalize();
        Files.createDirectories(backupsDir);
        try (var existing = Files.list(backupsDir)) {
            existing.filter(Files::isRegularFile).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (Exception ignored) {
                }
            });
        }

        String learner = "backup_viewer_" + UUID.randomUUID().toString().substring(0, 8);
        userService.createUser(new CreateUserRequest(learner, "LearnerPassword1234!", Role.USER));
        Cookie userSession = loginPasswordOnly(learner, "LearnerPassword1234!");

        MvcResult emptyBackup = mockMvc.perform(get("/api/backups/latest").cookie(userSession))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode emptyNode = jsonMapper.readTree(emptyBackup.getResponse().getContentAsString());
        assertThat(emptyNode.has("createdAt")).isTrue();
        assertThat(emptyNode.get("createdAt").isNull()).isTrue();

        Path partFile = backupsDir.resolve("workbookly_2026-12-22_0400.dump.part");
        Files.writeString(partFile, "incomplete", StandardCharsets.UTF_8);

        mockMvc.perform(get("/api/backups/latest").cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdAt").isEmpty());

        Path dumpFile = backupsDir.resolve("workbookly_2026-12-22_0200.dump");
        Files.writeString(dumpFile, "PGDMP", StandardCharsets.UTF_8);
        Files.setLastModifiedTime(dumpFile, FileTime.from(Instant.parse("2026-12-22T02:00:00Z")));

        mockMvc.perform(get("/api/backups/latest").cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdAt").value("2026-12-22T02:00:00Z"));

        mockMvc.perform(post("/api/internal/backups/record"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        mockMvc.perform(post("/api/internal/backups/record")
                        .header("X-Cron-Token", "wrong-token"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/internal/backups/record")
                        .header("X-Cron-Token", "test-cron-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"createdAt\":\"2026-12-22T03:00:00Z\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdAt").value("2026-12-22T03:00:00Z"));

        mockMvc.perform(get("/api/backups/latest").cookie(userSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdAt").value("2026-12-22T03:00:00Z"));

        String orphanKey = "users/orphan/books/b1/units/orphan.pdf";
        fileStorage.store(orphanKey, new ByteArrayInputStream("orphan".getBytes(StandardCharsets.UTF_8)));
        pendingDeletionRepository.save(new PendingFileDeletion(
                UUID.randomUUID(), orphanKey, "Temporary I/O failure", Instant.now(clock)
        ));

        mockMvc.perform(post("/api/internal/storage/cleanup")
                        .header("X-Cron-Token", "test-cron-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.processed").value(1))
                .andExpect(jsonPath("$.deleted").value(1))
                .andExpect(jsonPath("$.failed").value(0));

        assertThat(fileStorage.exists(orphanKey)).isFalse();
        assertThat(pendingDeletionRepository.count()).isZero();

        mockMvc.perform(post("/api/internal/demo/reset")
                        .header("Authorization", "Bearer test-cron-token"))
                .andExpect(status().isNoContent());

        String scheduledOrphanKey = "users/orphan/books/b2/units/scheduled-orphan.pdf";
        fileStorage.store(scheduledOrphanKey, new ByteArrayInputStream("orphan2".getBytes(StandardCharsets.UTF_8)));
        pendingDeletionRepository.save(new PendingFileDeletion(
                UUID.randomUUID(), scheduledOrphanKey, "Temporary I/O failure", Instant.now(clock)
        ));

        scheduledMaintenanceJob.runPeriodicCleanup();

        assertThat(fileStorage.exists(scheduledOrphanKey)).isFalse();
        assertThat(pendingDeletionRepository.count()).isZero();
    }

    @Test
    @DisplayName("GET /v3/api-docs should match all 27 public operations from frontend/api/openapi.yaml and hide internal routes")
    void shouldExposeCompleteMatchingOpenApiContract() throws Exception {
        MvcResult docsResult = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode root = jsonMapper.readTree(docsResult.getResponse().getContentAsString());
        JsonNode paths = root.get("paths");

        Map<String, Map<String, String>> expectedOperations = Map.ofEntries(
                Map.entry("/api/auth/login", Map.of("post", "login")),
                Map.entry("/api/auth/totp", Map.of("post", "verifyTotp")),
                Map.entry("/api/auth/demo", Map.of("post", "loginDemo")),
                Map.entry("/api/auth/logout", Map.of("post", "logout")),
                Map.entry("/api/me", Map.of("get", "getMe")),
                Map.entry("/api/me/totp/setup", Map.of("post", "setupTotp")),
                Map.entry("/api/me/totp/confirm", Map.of("post", "confirmTotp")),
                Map.entry("/api/books", Map.of("get", "getBooks", "post", "createBook")),
                Map.entry("/api/books/{bookId}", Map.of("delete", "deleteBook")),
                Map.entry("/api/books/{bookId}/export", Map.of("get", "exportAnswers")),
                Map.entry("/api/books/{bookId}/import", Map.of("post", "importAnswers")),
                Map.entry("/api/books/{bookId}/config", Map.of("get", "getBookConfig", "put", "saveBookConfig")),
                Map.entry("/api/books/{bookId}/config/full", Map.of("get", "getFullBookConfig")),
                Map.entry("/api/books/{bookId}/config/versions", Map.of("get", "getConfigVersions")),
                Map.entry("/api/books/{bookId}/progress", Map.of("get", "getBookProgress")),
                Map.entry("/api/books/{bookId}/position", Map.of("put", "saveBookPosition")),
                Map.entry("/api/units/{unitId}/pdf", Map.of("get", "getUnitPdf")),
                Map.entry("/api/media/{mediaId}", Map.of("get", "getMedia")),
                Map.entry("/api/books/{bookId}/answers", Map.of("get", "getAnswers", "put", "saveAnswers")),
                Map.entry("/api/books/{bookId}/exercises/{exerciseId}/check", Map.of("post", "checkExercise")),
                Map.entry("/api/books/{bookId}/exercises/{exerciseId}/explanations", Map.of("get", "getExplanations")),
                Map.entry("/api/backups/latest", Map.of("get", "getLatestBackup")),
                Map.entry("/api/admin/users", Map.of("get", "getUsers", "post", "createUser"))
        );

        for (Map.Entry<String, Map<String, String>> pathEntry : expectedOperations.entrySet()) {
            String path = pathEntry.getKey();
            assertThat(paths.has(path)).as("OpenAPI path " + path).isTrue();
            JsonNode pathNode = paths.get(path);
            for (Map.Entry<String, String> methodEntry : pathEntry.getValue().entrySet()) {
                String method = methodEntry.getKey();
                String expectedOpId = methodEntry.getValue();
                assertThat(pathNode.has(method)).as(method.toUpperCase() + " " + path).isTrue();
                assertThat(pathNode.get(method).get("operationId").asString())
                        .as("operationId for " + method.toUpperCase() + " " + path)
                        .isEqualTo(expectedOpId);
            }
        }

        assertThat(paths.has("/actuator/health")).isFalse();
        assertThat(paths.has("/api/files/{token}")).isFalse();
        assertThat(paths.has("/api/internal/demo/reset")).isFalse();

        JsonNode schemas = root.get("components").get("schemas");
        List<String> requiredSchemas = List.of(
                "Role",
                "LoginRequest",
                "LoginResponse",
                "VerifyTotpRequest",
                "ConfirmTotpRequest",
                "Me",
                "TotpSetup",
                "RecoveryCodes",
                "BookPosition",
                "UnitProgress",
                "BookSummary",
                "AnswersBackup",
                "Answer",
                "CheckScore",
                "ExerciseCheck",
                "UnitAnswers",
                "SaveAnswersRequest",
                "SaveAnswersResponse",
                "FieldExplanation",
                "SignedUrl",
                "LatestBackup",
                "ConfigVersion",
                "SaveBookConfigRequest",
                "BookConfigResponse",
                "BookConfig",
                "ConfigMedia",
                "ConfigUnit",
                "ConfigExercise",
                "FieldType",
                "ConfigField",
                "FieldOption",
                "Box",
                "User",
                "CreateUserRequest"
        );
        for (String schemaName : requiredSchemas) {
            assertThat(schemas.has(schemaName)).as("OpenAPI schema " + schemaName).isTrue();
        }
    }

    private Cookie loginPasswordOnly(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return extractCookie(result, "WB_SESSION");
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
