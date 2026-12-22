package com.workbookly.book;

import com.workbookly.storage.FileStorage;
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
import org.springframework.http.HttpHeaders;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Books, config versioning, signed URLs, HTTP Range, and demo book seeding")
class BookIntegrationTest {

    private static final String SAMPLE_CONFIG_JSON = """
            {
              "schemaVersion": 1,
              "book": {
                "title": "Sample Workbook",
                "edition": "2nd edition"
              },
              "media": [
                {
                  "id": "audio-1",
                  "type": "audio",
                  "label": "1.01",
                  "file": "audio-1.mp3"
                }
              ],
              "units": [
                {
                  "number": 1,
                  "title": "Starter Unit",
                  "file": "unit-01.pdf",
                  "pageFrom": 4,
                  "pageTo": 5,
                  "exercises": [
                    {
                      "id": "u1-ex1",
                      "page": 1,
                      "y": 0.125,
                      "label": "1",
                      "instruction": "Complete the sentence.",
                      "explanation": "General rule",
                      "explanationNeedsReview": true,
                      "mediaIds": ["audio-1"],
                      "fields": [
                        {
                          "id": "u1-ex1-q1",
                          "type": "text",
                          "box": { "x": 0.1, "y": 0.2, "w": 0.3, "h": 0.03 },
                          "answers": ["works"],
                          "explanation": "Secret field explanation",
                          "explanationNeedsReview": true,
                          "needsReview": true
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
    private DemoBookSeeder demoBookSeeder;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private BookUnitRepository unitRepository;

    @Autowired
    private FileStorage fileStorage;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private TransactionTemplate transactionTemplate;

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
    @DisplayName("Should upload book, strip secrets on GET /config, version config edits, serve signed files with Range, and clean up on delete")
    void shouldManageBookLifecycleAndSignedRangeStreaming() throws Exception {
        Cookie ownerSession = createAndLoginUser("book_owner");

        byte[] pdfBytes = "%PDF-1.4-FAKE-PDF-CONTENT-0123456789".getBytes(StandardCharsets.UTF_8);
        byte[] mp3Bytes = "ID3-FAKE-AUDIO-STREAM-ABCDEFGHIJKLMNOPQRSTUVWXYZ".getBytes(StandardCharsets.UTF_8);

        MockMultipartFile configPart = new MockMultipartFile(
                "config", "config.json", MediaType.APPLICATION_JSON_VALUE, SAMPLE_CONFIG_JSON.getBytes(StandardCharsets.UTF_8)
        );
        MockMultipartFile pdfPart = new MockMultipartFile(
                "files", "unit-01.pdf", MediaType.APPLICATION_PDF_VALUE, pdfBytes
        );
        MockMultipartFile mp3Part = new MockMultipartFile(
                "files", "audio-1.mp3", "audio/mpeg", mp3Bytes
        );

        MvcResult createResult = mockMvc.perform(multipart("/api/books")
                        .file(configPart)
                        .file(pdfPart)
                        .file(mp3Part)
                        .cookie(ownerSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Sample Workbook"))
                .andExpect(jsonPath("$.edition").value("2nd edition"))
                .andExpect(jsonPath("$.exerciseCount").value(1))
                .andExpect(jsonPath("$.units[0].total").value(1))
                .andExpect(jsonPath("$.units[0].answered").value(0))
                .andReturn();

        JsonNode createdBook = jsonMapper.readTree(createResult.getResponse().getContentAsString());
        UUID bookId = UUID.fromString(createdBook.get("id").asString());
        String unitStorageKey = unitRepository.findByBookIdOrderByNumberAsc(bookId).getFirst().getStorageKey();
        assertThat(fileStorage.exists(unitStorageKey)).isTrue();

        MvcResult strippedResult = mockMvc.perform(get("/api/books/" + bookId + "/config")
                        .cookie(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.config.units[0].exercises[0].y").value(0.125))
                .andExpect(jsonPath("$.config.units[0].exercises[0].explanation").value("General rule"))
                .andExpect(jsonPath("$.config.units[0].exercises[0].explanationNeedsReview").doesNotExist())
                .andExpect(jsonPath("$.config.units[0].exercises[0].fields[0].answers").doesNotExist())
                .andExpect(jsonPath("$.config.units[0].exercises[0].fields[0].explanation").doesNotExist())
                .andExpect(jsonPath("$.config.units[0].exercises[0].fields[0].needsReview").doesNotExist())
                .andReturn();

        JsonNode strippedJson = jsonMapper.readTree(strippedResult.getResponse().getContentAsString());
        String unitId = strippedJson.get("unitFiles").get(0).get("unitId").asString();
        String mediaId = strippedJson.get("mediaFiles").get(0).get("mediaId").asString();

        MvcResult fullResult = mockMvc.perform(get("/api/books/" + bookId + "/config/full")
                        .cookie(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.config.units[0].exercises[0].fields[0].answers[0]").value("works"))
                .andExpect(jsonPath("$.config.units[0].exercises[0].fields[0].explanation").value("Secret field explanation"))
                .andReturn();

        JsonNode fullConfigNode = jsonMapper.readTree(fullResult.getResponse().getContentAsString()).get("config");
        String updatedConfigJson = fullConfigNode.toString().replace("Sample Workbook", "Sample Workbook Revised");

        mockMvc.perform(put("/api/books/" + bookId + "/config")
                        .cookie(ownerSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"baseVersion\":1,\"config\":" + updatedConfigJson + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2));

        mockMvc.perform(put("/api/books/" + bookId + "/config")
                        .cookie(ownerSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"baseVersion\":1,\"config\":" + updatedConfigJson + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VERSION_CONFLICT"));

        String unknownUnitConfigJson = updatedConfigJson.replace("\"number\":1", "\"number\":99");
        mockMvc.perform(put("/api/books/" + bookId + "/config")
                        .cookie(ownerSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"baseVersion\":2,\"config\":" + unknownUnitConfigJson + "}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION"));

        mockMvc.perform(get("/api/books/" + bookId + "/config/versions")
                        .cookie(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].version").value(2))
                .andExpect(jsonPath("$[1].version").value(1));

        mockMvc.perform(get("/api/books/" + bookId + "/config/full")
                        .param("version", "1")
                        .cookie(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.config.book.title").value("Sample Workbook"));

        mockMvc.perform(put("/api/books/" + bookId + "/position")
                        .cookie(ownerSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"unitNumber\":1,\"page\":5}"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/books").cookie(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Sample Workbook Revised"))
                .andExpect(jsonPath("$[0].lastPosition.unitNumber").value(1))
                .andExpect(jsonPath("$[0].lastPosition.page").value(5));

        MvcResult pdfUrlResult = mockMvc.perform(get("/api/units/" + unitId + "/pdf")
                        .cookie(ownerSession))
                .andExpect(status().isOk())
                .andReturn();
        String pdfSignedUrl = jsonMapper.readTree(pdfUrlResult.getResponse().getContentAsString()).get("url").asString();

        MvcResult pdfDownload = mockMvc.perform(get(pdfSignedUrl))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCEPT_RANGES, "bytes"))
                .andReturn();
        assertThat(pdfDownload.getResponse().getContentAsByteArray()).isEqualTo(pdfBytes);

        MvcResult mediaUrlResult = mockMvc.perform(get("/api/media/" + mediaId)
                        .cookie(ownerSession))
                .andExpect(status().isOk())
                .andReturn();
        String mediaSignedUrl = jsonMapper.readTree(mediaUrlResult.getResponse().getContentAsString()).get("url").asString();

        MvcResult rangeDownload = mockMvc.perform(get(mediaSignedUrl)
                        .header(HttpHeaders.RANGE, "bytes=4-13"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 4-13/" + mp3Bytes.length))
                .andReturn();
        assertThat(rangeDownload.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo("FAKE-AUDIO");

        mockMvc.perform(get(mediaSignedUrl)
                        .header(HttpHeaders.RANGE, "bytes=9999-10000"))
                .andExpect(status().isRequestedRangeNotSatisfiable());

        Cookie otherUserSession = createAndLoginUser("other_user");
        mockMvc.perform(get("/api/books/" + bookId + "/config").cookie(otherUserSession))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(get("/api/units/" + unitId + "/pdf").cookie(otherUserSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/books/" + bookId)
                        .cookie(otherUserSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/books/" + bookId)
                        .cookie(ownerSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent());

        assertThat(fileStorage.exists(unitStorageKey)).isFalse();
    }

    @Test
    @DisplayName("Should seed demo book directory for DEMO account and block DEMO upload/edit/delete")
    void shouldSeedRealDemoBookAndEnforceDemoRestrictions(@TempDir Path demoDir) throws Exception {
        String demoConfigJson = """
                {
                  "schemaVersion": 1,
                  "book": {
                    "title": "Everyday English",
                    "edition": "1st edition",
                    "demo": true
                  },
                  "media": [
                    { "id": "audio-1-02", "type": "audio", "label": "1.02", "file": "audio-1-02.mp3" },
                    { "id": "video-3-1", "type": "video", "label": "3.1", "file": "video-3-1.mp4" }
                  ],
                  "units": [
                    {
                      "number": 1,
                      "title": "Home",
                      "file": "unit-01.pdf",
                      "pageFrom": 4,
                      "pageTo": 5,
                      "exercises": [
                        {
                          "id": "u1-p4-ex1",
                          "page": 1,
                          "y": 0.1153,
                          "label": "1",
                          "instruction": "Complete.",
                          "mediaIds": ["audio-1-02"],
                          "fields": [
                            {
                              "id": "u1-p4-ex1-q1",
                              "type": "text",
                              "box": { "x": 0.17, "y": 0.15, "w": 0.14, "h": 0.02 },
                              "answers": ["live"],
                              "explanation": "Present simple."
                            }
                          ]
                        }
                      ]
                    },
                    {
                      "number": 2,
                      "title": "Habits",
                      "file": "unit-02.pdf",
                      "pageFrom": 6,
                      "pageTo": 7,
                      "exercises": []
                    },
                    {
                      "number": 3,
                      "title": "Journeys",
                      "file": "unit-03.pdf",
                      "pageFrom": 8,
                      "pageTo": 9,
                      "exercises": []
                    }
                  ]
                }
                """;
        Files.writeString(demoDir.resolve("config.json"), demoConfigJson, StandardCharsets.UTF_8);
        Files.writeString(demoDir.resolve("unit-01.pdf"), "%PDF-1.4 u1", StandardCharsets.UTF_8);
        Files.writeString(demoDir.resolve("unit-02.pdf"), "%PDF-1.4 u2", StandardCharsets.UTF_8);
        Files.writeString(demoDir.resolve("unit-03.pdf"), "%PDF-1.4 u3", StandardCharsets.UTF_8);
        Files.writeString(demoDir.resolve("audio-1-02.mp3"), "ID3 audio", StandardCharsets.UTF_8);
        Files.writeString(demoDir.resolve("video-3-1.mp4"), "MP4 video", StandardCharsets.UTF_8);

        transactionTemplate.executeWithoutResult(
                status -> bookRepository.deleteByOwnerIdDirect(userService.ensureDemoUser().getId())
        );

        assertThat(demoBookSeeder.seedFromDirectoryIfPresent(demoDir)).isTrue();
        assertThat(demoBookSeeder.seedFromDirectoryIfPresent(demoDir)).isFalse();

        MvcResult demoLogin = mockMvc.perform(post("/api/auth/demo")
                        .cookie(xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isNoContent())
                .andReturn();
        Cookie demoSession = extractCookie(demoLogin, "WB_SESSION");

        MvcResult booksResult = mockMvc.perform(get("/api/books").cookie(demoSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Everyday English"))
                .andExpect(jsonPath("$[0].demo").value(true))
                .andExpect(jsonPath("$[0].units.length()").value(3))
                .andExpect(jsonPath("$[0].exerciseCount").value(1))
                .andReturn();

        String demoBookId = jsonMapper.readTree(booksResult.getResponse().getContentAsString())
                .get(0).get("id").asString();

        mockMvc.perform(get("/api/books/" + demoBookId + "/config").cookie(demoSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.config.units[0].exercises[0].y").value(0.1153))
                .andExpect(jsonPath("$.config.units[0].exercises[0].fields[0].answers").doesNotExist());

        mockMvc.perform(get("/api/books/" + demoBookId + "/config/full").cookie(demoSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(get("/api/books/" + demoBookId + "/config/versions").cookie(demoSession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        mockMvc.perform(delete("/api/books/" + demoBookId)
                        .cookie(demoSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        MockMultipartFile configPart = new MockMultipartFile(
                "config", "config.json", MediaType.APPLICATION_JSON_VALUE, SAMPLE_CONFIG_JSON.getBytes(StandardCharsets.UTF_8)
        );
        MockMultipartFile pdfPart = new MockMultipartFile(
                "files", "unit-01.pdf", MediaType.APPLICATION_PDF_VALUE, "%PDF-1.4".getBytes(StandardCharsets.UTF_8)
        );
        mockMvc.perform(multipart("/api/books")
                        .file(configPart)
                        .file(pdfPart)
                        .cookie(demoSession, xsrf)
                        .header("X-XSRF-TOKEN", xsrf.getValue()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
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
