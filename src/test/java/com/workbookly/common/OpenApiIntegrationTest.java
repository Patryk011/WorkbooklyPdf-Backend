package com.workbookly.common;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("test")
@DisplayName("OpenAPI document, the source of the frontend types")
class OpenApiIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    private ResultActions document;

    @BeforeEach
    void setUp() throws Exception {
        document = MockMvcBuilders.webAppContextSetup(context).build()
                .perform(get("/v3/api-docs"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Should mark every response field as required and only nullable ones as null")
    void shouldDescribeResponseFields() throws Exception {
        document
                .andExpect(jsonPath("$.components.schemas.BookSummary.required", containsInAnyOrder(
                        "id", "title", "edition", "demo", "units", "exerciseCount", "lastPosition")))
                .andExpect(jsonPath("$.components.schemas.BookSummary.properties.title.type").value("string"))
                .andExpect(jsonPath("$.components.schemas.BookSummary.properties.edition.type",
                        containsInAnyOrder("string", "null")))
                .andExpect(jsonPath("$.components.schemas.BookSummary.properties.lastPosition.oneOf[1].type").value("null"));
    }

    @Test
    @DisplayName("Should keep fields left out of the JSON optional")
    void shouldKeepOmittedFieldsOptional() throws Exception {
        document.andExpect(jsonPath("$.components.schemas.ConfigField.required",
                containsInAnyOrder("id", "type", "box")));
    }

    @Test
    @DisplayName("Should describe real status codes and the problem response")
    void shouldDescribeStatusCodesAndProblems() throws Exception {
        document
                .andExpect(jsonPath("$.paths['/api/books'].post.responses.keys()", containsInAnyOrder("201", "default")))
                .andExpect(jsonPath("$.paths['/api/books'].post.requestBody.content['multipart/form-data'].schema.required",
                        containsInAnyOrder("config", "files")))
                .andExpect(jsonPath("$.paths['/api/auth/logout'].post.responses.keys()",
                        containsInAnyOrder("204", "default")))
                .andExpect(jsonPath("$.paths['/api/me'].get.responses.default.content"
                        + "['application/problem+json'].schema.$ref").value("#/components/schemas/Problem"))
                .andExpect(jsonPath("$.components.schemas.Problem.required", contains("status")));
    }
}
