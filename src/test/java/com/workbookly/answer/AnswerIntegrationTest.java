package com.workbookly.answer;

import com.workbookly.auth.AuthService;
import com.workbookly.book.BookRepository;
import com.workbookly.book.DemoBookSeeder;
import com.workbookly.user.Role;
import com.workbookly.user.UserService;
import com.workbookly.user.dto.CreateUserRequest;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Answers, exercise checking, explanations guard, export/import, and demo reset")
class AnswerIntegrationTest {

    private static final String BOOK_CONFIG_JSON = """
            {
              "schemaVersion": 1,
              "book": { "title": "Grammar Practice", "edition": "1st" },
              "media": [],
              "units": [
                {
                  "number": 1,
                  "title": "Present Tenses",
                  "file": "unit-01.pdf",
                  "pageFrom": 4,
                  "pageTo": 5,
                  "exercises": [
                    {
                      "id": "u1-ex1",
                      "page": 1,
                      "y": 0.12,
                      "label": "1",
                      "instruction": "Complete the sentences.",
                      "fields": [
                        {
                          "id": "u1-ex1-q1",
                          "type": "text",
                          "box": { "x": 0.1, "y": 0.2, "w": 0.2, "h": 0.03 },
                          "answers": ["doesn't work"],
                          "explanation": "Use present simple negative."
                        },
                        {
                          "id": "u1-ex1-q2",
                          "type": "choice",
                          "box": { "x": 0.1, "y": 0.3, "w": 0.4, "h": 0.03 },
                          "options": [
                            { "value": "a", "text": "some" },
                            { "value": "b", "text": "any" }
                          ],
                          "answers": ["b"],
                          "explanation": "Use any in negatives."
                        },
                        {
                          "id": "u1-ex1-open",
                          "type": "open",
                          "box": { "x": 0.1, "y": 0.5, "w": 0.7, "h": 0.2 }
                        }
                      ]
                    }
                  ]
                }
              ]
            }
            """;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserService userService;

    @Autowired
    private AuthService authService;

    @Autowired
    private DemoBookSeeder demoBookSeeder;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    private MockMvc mockMvc;
    private Cookie xsrf;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
        xsrf = mockMvc.perform(get("/api/me")).andReturn().getResponse().getCookie("XSRF-TOKEN");
    }

    @Test
    @DisplayName("Should guard explanations before check, score exercise with contractions, track previous score, reset isCorrect on edit, and export/import backup")
    void shouldHandleFullAnswerAndCheckLifecycle() throws Exception {
        Cookie session = createAndLoginUser("student");
        String bookId = uploadBook(session);

        mockMvc.perform(get("/api/books/" + bookId + "/exercises/u1-ex1/explanations")
                        .cookie(session))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOT_CHECKED"));

        mockMvc.perform(put("/api/books/" + bookId + "/answers")
                        .cookie(session, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "answers": [
                                    { "fieldId": "u1-ex1-q1", "value": "does not work." },
                                    { "fieldId": "u1-ex1-q2", "value": "a" },
                                    { "fieldId": "u1-ex1-open", "value": "My essay response" }
                                  ]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.savedAt").isNotEmpty());

        mockMvc.perform(get("/api/books/" + bookId + "/progress").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].answered").value(3))
                .andExpect(jsonPath("$[0].total").value(3));

        mockMvc.perform(post("/api/books/" + bookId + "/exercises/u1-ex1/check")
                        .cookie(session, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(1))
                .andExpect(jsonPath("$.maxScore").value(2))
                .andExpect(jsonPath("$.previous").isEmpty())
                .andExpect(jsonPath("$.results.length()").value(2))
                .andExpect(jsonPath("$.results[0].fieldId").value("u1-ex1-q1"))
                .andExpect(jsonPath("$.results[0].isCorrect").value(true))
                .andExpect(jsonPath("$.results[1].fieldId").value("u1-ex1-q2"))
                .andExpect(jsonPath("$.results[1].isCorrect").value(false));

        mockMvc.perform(get("/api/books/" + bookId + "/exercises/u1-ex1/explanations")
                        .cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].answers[0]").value("doesn't work"))
                .andExpect(jsonPath("$[0].explanation").value("Use present simple negative."));

        mockMvc.perform(get("/api/books/" + bookId + "/answers")
                        .param("unit", "1")
                        .cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checks.length()").value(1))
                .andExpect(jsonPath("$.checks[0].score").value(1));

        mockMvc.perform(put("/api/books/" + bookId + "/answers")
                        .cookie(session, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "answers": [
                                    { "fieldId": "u1-ex1-q1", "value": "does not work." },
                                    { "fieldId": "u1-ex1-q2", "value": "b" }
                                  ]
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/books/" + bookId + "/answers")
                        .param("unit", "1")
                        .cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checks.length()").value(0))
                .andExpect(jsonPath("$.answers[0].isCorrect").value(true))
                .andExpect(jsonPath("$.answers[1].isCorrect").isEmpty());

        mockMvc.perform(post("/api/books/" + bookId + "/exercises/u1-ex1/check")
                        .cookie(session, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(2))
                .andExpect(jsonPath("$.maxScore").value(2))
                .andExpect(jsonPath("$.previous.score").value(1));

        MvcResult exportResult = mockMvc.perform(get("/api/books/" + bookId + "/export")
                        .cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.schemaVersion").value(1))
                .andExpect(jsonPath("$.bookTitle").value("Grammar Practice"))
                .andExpect(jsonPath("$.answers.length()").value(3))
                .andExpect(jsonPath("$.checks.length()").value(2))
                .andReturn();
        String backupJson = exportResult.getResponse().getContentAsString();

        mockMvc.perform(put("/api/books/" + bookId + "/answers")
                        .cookie(session, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":[{\"fieldId\":\"u1-ex1-q1\",\"value\":\"\"}]}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/books/" + bookId + "/progress").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].answered").value(2));

        mockMvc.perform(post("/api/books/" + bookId + "/import")
                        .cookie(session, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(backupJson))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/books/" + bookId + "/progress").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].answered").value(3));

        Cookie otherSession = createAndLoginUser("other_student");
        mockMvc.perform(get("/api/books/" + bookId + "/answers").param("unit", "1").cookie(otherSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/books/" + bookId + "/export").cookie(otherSession))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Should clear demo account answers, checks, and book position on demo reset")
    void shouldResetDemoUserData(@TempDir Path demoDir) throws Exception {
        transactionTemplate.executeWithoutResult(
                status -> bookRepository.deleteByOwnerIdDirect(userService.ensureDemoUser().getId())
        );
        Files.writeString(demoDir.resolve("config.json"), BOOK_CONFIG_JSON, StandardCharsets.UTF_8);
        Files.writeString(demoDir.resolve("unit-01.pdf"), "%PDF-1.4 demo", StandardCharsets.UTF_8);
        demoBookSeeder.seedFromDirectoryIfPresent(demoDir);

        MvcResult demoLogin = mockMvc.perform(post("/api/auth/demo")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie demoSession = extractCookie(demoLogin, "WB_SESSION");

        MvcResult booksResult = mockMvc.perform(get("/api/books").cookie(demoSession)).andReturn();
        String demoBookId = jsonMapper.readTree(booksResult.getResponse().getContentAsString())
                .get(0).get("id").asString();

        mockMvc.perform(put("/api/books/" + demoBookId + "/answers")
                        .cookie(demoSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answers\":[{\"fieldId\":\"u1-ex1-q1\",\"value\":\"doesn't work\"}]}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/books/" + demoBookId + "/position")
                        .cookie(demoSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitNumber\":1,\"page\":5}"))
                .andExpect(status().isNoContent());

        authService.forceResetDemoData();

        MvcResult afterResetBooks = mockMvc.perform(get("/api/books").cookie(demoSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].units[0].answered").value(0))
                .andExpect(jsonPath("$[0].lastPosition").isEmpty())
                .andReturn();
        JsonNode bookNode = jsonMapper.readTree(afterResetBooks.getResponse().getContentAsString()).get(0);
        assertThat(bookNode.get("lastPosition").isNull()).isTrue();
    }

    private String uploadBook(Cookie session) throws Exception {
        MockMultipartFile configPart = new MockMultipartFile(
                "config", "config.json", MediaType.APPLICATION_JSON_VALUE, BOOK_CONFIG_JSON.getBytes(StandardCharsets.UTF_8)
        );
        MockMultipartFile pdfPart = new MockMultipartFile(
                "files", "unit-01.pdf", MediaType.APPLICATION_PDF_VALUE, "%PDF-1.4 test".getBytes(StandardCharsets.UTF_8)
        );
        MvcResult createResult = mockMvc.perform(multipart("/api/books")
                        .file(configPart)
                        .file(pdfPart)
                        .cookie(session, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isCreated())
                .andReturn();
        return jsonMapper.readTree(createResult.getResponse().getContentAsString()).get("id").asString();
    }

    private Cookie createAndLoginUser(String prefix) throws Exception {
        String username = prefix + "_" + UUID.randomUUID().toString().substring(0, 8);
        String password = "StrongPassword1234!";
        userService.createUser(new CreateUserRequest(username, password, Role.USER));

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return extractCookie(loginResult, "WB_SESSION");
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
