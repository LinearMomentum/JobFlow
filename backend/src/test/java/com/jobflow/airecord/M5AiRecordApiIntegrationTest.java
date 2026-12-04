package com.jobflow.airecord;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class M5AiRecordApiIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.update("DELETE FROM ai_task");
        jdbcTemplate.update("DELETE FROM project_ai_record");
        jdbcTemplate.update("DELETE FROM qa_translation");
        jdbcTemplate.update("DELETE FROM qa_item");
        jdbcTemplate.update("DELETE FROM round_review");
        jdbcTemplate.update("DELETE FROM reverse_question");
        jdbcTemplate.update("DELETE FROM project_attachment");
        jdbcTemplate.update("DELETE FROM project_self_intro");
        jdbcTemplate.update("DELETE FROM ai_config");
        jdbcTemplate.update("DELETE FROM project_round");
        jdbcTemplate.update("DELETE FROM project");
    }

    @Test
    void listRecordsSortedDescWithPagination() throws Exception {
        long projectId = createProject("Acme", "Java Engineer");
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        insertRecord(projectId, "self_intro_initial", "prompt 1", "result 1",
                now.minus(2, ChronoUnit.MINUTES));
        insertRecord(projectId, "interview_review", "prompt 2", "result 2",
                now.minus(1, ChronoUnit.MINUTES));
        insertRecord(projectId, "reverse_question_initial", "prompt 3", "result 3", now);

        JsonNode all = perform(get("/api/v1/projects/" + projectId + "/ai-records"), 200)
                .path("data");
        assertThat(all.path("total").asLong()).isEqualTo(3);
        assertThat(all.path("items").size()).isEqualTo(3);
        assertThat(all.path("items").get(0).path("sceneType").asText())
                .isEqualTo("reverse_question_initial");
        assertThat(all.path("items").get(2).path("sceneType").asText())
                .isEqualTo("self_intro_initial");
        assertThat(all.path("items").get(0).path("triggerText").asText()).isEqualTo("prompt 3");
        assertThat(all.path("items").get(0).path("createdAt").asText()).isNotBlank();

        JsonNode firstPage = perform(get("/api/v1/projects/" + projectId + "/ai-records")
                .param("page", "1")
                .param("pageSize", "2"), 200).path("data");
        assertThat(firstPage.path("items").size()).isEqualTo(2);
        assertThat(firstPage.path("totalPages").asInt()).isEqualTo(2);

        JsonNode secondPage = perform(get("/api/v1/projects/" + projectId + "/ai-records")
                .param("page", "2")
                .param("pageSize", "2"), 200).path("data");
        assertThat(secondPage.path("items").size()).isEqualTo(1);
        assertThat(secondPage.path("items").get(0).path("sceneType").asText())
                .isEqualTo("self_intro_initial");
    }

    @Test
    void filterBySceneTypeAndValidateParameters() throws Exception {
        long projectId = createProject("Acme", "Java Engineer");
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        insertRecord(projectId, "self_intro_initial", "prompt 1", "result 1", now);
        insertRecord(projectId, "interview_review", "prompt 2", "result 2", now);

        JsonNode filtered = perform(get("/api/v1/projects/" + projectId + "/ai-records")
                .param("sceneType", "interview_review"), 200).path("data");
        assertThat(filtered.path("total").asLong()).isEqualTo(1);
        assertThat(filtered.path("items").get(0).path("sceneType").asText())
                .isEqualTo("interview_review");

        JsonNode invalidType = perform(get("/api/v1/projects/" + projectId + "/ai-records")
                .param("sceneType", "unknown_scene"), 400).path("error");
        assertThat(invalidType.path("code").asText()).isEqualTo("VALIDATION_ERROR");

        perform(get("/api/v1/projects/" + projectId + "/ai-records")
                .param("page", "0"), 400);
        perform(get("/api/v1/projects/" + projectId + "/ai-records")
                .param("pageSize", "101"), 400);

        JsonNode missingProject = perform(get("/api/v1/projects/999999/ai-records"), 404)
                .path("error");
        assertThat(missingProject.path("code").asText()).isEqualTo("PROJECT_NOT_FOUND");
    }

    @Test
    void aiRecordsAreReadOnly() throws Exception {
        long projectId = createProject("Acme", "Java Engineer");
        perform(post("/api/v1/projects/" + projectId + "/ai-records"), 405);
        perform(delete("/api/v1/projects/" + projectId + "/ai-records"), 405);
    }

    private long createProject(String companyName, String jobTitle) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("projectType", "company_interview");
        body.put("companyName", companyName);
        body.put("jobTitle", jobTitle);
        body.put("jobDescription", "Java backend development");
        return perform(post("/api/v1/projects").contentType(JSON)
                .content(objectMapper.writeValueAsString(body)), 201)
                .path("data").path("project").path("id").asLong();
    }

    private void insertRecord(long projectId, String sceneType, String trigger, String result,
            Instant createdAt) {
        jdbcTemplate.update(
                "INSERT INTO project_ai_record(project_id, scene_type, trigger_text, result_text, "
                        + "created_at) VALUES (?, ?, ?, ?, ?)",
                projectId, sceneType, trigger, result, Timestamp.from(createdAt));
    }

    private JsonNode perform(MockHttpServletRequestBuilder request, int expectedStatus)
            throws Exception {
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().is(expectedStatus))
                .andReturn();
        return objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
