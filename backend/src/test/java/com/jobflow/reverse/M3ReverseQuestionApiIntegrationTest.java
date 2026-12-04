package com.jobflow.reverse;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jobflow.support.AiStubServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class M3ReverseQuestionApiIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;

    private static AiStubServer aiStub;

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeAll
    static void startStub() throws Exception {
        aiStub = AiStubServer.start();
    }

    @AfterAll
    static void stopStub() {
        aiStub.close();
    }

    @BeforeEach
    void cleanDatabase() {
        aiStub.reset();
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
    void firstRoundCandidatesSaveAndValidation() throws Exception {
        long projectId = createProject("Acme", "Java Engineer");
        long roundId = createRound(projectId, "First", "2026-12-01", 60);

        JsonNode list = getReverse(projectId, roundId);
        assertThat(list.path("canGenerate").asBoolean()).isTrue();
        assertThat(list.path("generateBlockedReason").isNull()).isTrue();
        assertThat(list.path("canRewrite").asBoolean()).isFalse();
        assertThat(list.path("rewriteBlockedReason").asText()).isEqualTo("FIRST_ROUND");
        assertThat(list.path("previousRoundId").isNull()).isTrue();
        assertThat(list.path("items").isEmpty()).isTrue();

        JsonNode notConfigured = perform(post(reverseUrl(projectId, roundId) + "/candidates"), 409)
                .path("error");
        assertThat(notConfigured.path("code").asText()).isEqualTo("AI_NOT_CONFIGURED");

        enableAi();
        aiStub.setContent("- Candidate one\n- Candidate two\n1. Candidate three");
        JsonNode candidates = perform(post(reverseUrl(projectId, roundId) + "/candidates"), 200)
                .path("data").path("candidates");
        assertThat(candidates.size()).isEqualTo(3);
        assertThat(candidates.get(0).path("content").asText()).isEqualTo("Candidate one");
        assertThat(candidates.get(2).path("content").asText()).isEqualTo("Candidate three");

        assertThat(aiRecordCount(projectId, "reverse_question_initial")).isEqualTo(1);
        JsonNode overview = perform(get("/api/v1/projects/" + projectId + "/overview"), 200)
                .path("data");
        assertThat(overview.path("aiRecord").path("count").asLong()).isEqualTo(1);

        List<Map<String, Object>> items = new ArrayList<>();
        items.add(item("Q one", "note one", 0));
        items.add(item("Q two", null, 1));
        JsonNode saved = perform(put(reverseUrl(projectId, roundId)).contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of("items", items))), 200)
                .path("data");
        assertThat(saved.size()).isEqualTo(2);
        assertThat(saved.get(0).path("content").asText()).isEqualTo("Q one");
        assertThat(saved.get(0).path("note").asText()).isEqualTo("note one");
        assertThat(saved.get(1).path("note").isNull()).isTrue();

        JsonNode reread = getReverse(projectId, roundId);
        assertThat(reread.path("items").size()).isEqualTo(2);
        assertThat(reread.path("items").get(0).path("sortOrder").asInt()).isZero();

        perform(put(reverseUrl(projectId, roundId)).contentType(JSON)
                .content("{\"items\":[]}"), 200);
        assertThat(getReverse(projectId, roundId).path("items").isEmpty()).isTrue();

        perform(put(reverseUrl(projectId, roundId)).contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of("items",
                        List.of(item("   ", null, 0))))), 400);

        List<Map<String, Object>> tooMany = new ArrayList<>();
        for (int index = 0; index < 101; index++) {
            tooMany.add(item("Q" + index, null, index));
        }
        perform(put(reverseUrl(projectId, roundId)).contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of("items", tooMany))), 400);

        long secondRoundId = createRound(projectId, "Second", "2026-12-08", 60);
        JsonNode notApplicable = perform(post(reverseUrl(projectId, secondRoundId) + "/candidates"),
                409).path("error");
        assertThat(notApplicable.path("code").asText())
                .isEqualTo("REVERSE_ACTION_NOT_APPLICABLE");
    }

    @Test
    void rewriteRequiresPreviousReviewAndUsesContext() throws Exception {
        long projectId = createProject("Acme", "Java Engineer");
        long firstRoundId = createRound(projectId, "First", "2026-12-01", 60);
        long secondRoundId = createRound(projectId, "Second", "2026-12-08", 60);

        perform(put(reverseUrl(projectId, firstRoundId)).contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of("items",
                        List.of(item("previous reverse question", null, 0))))), 200);

        JsonNode beforeReview = getReverse(projectId, secondRoundId);
        assertThat(beforeReview.path("canRewrite").asBoolean()).isFalse();
        assertThat(beforeReview.path("rewriteBlockedReason").asText())
                .isEqualTo("PREVIOUS_REVIEW_REQUIRED");
        assertThat(beforeReview.path("previousRoundId").asLong()).isEqualTo(firstRoundId);
        assertThat(beforeReview.path("previousReviewAvailable").asBoolean()).isFalse();

        JsonNode noReview = perform(post(reverseUrl(projectId, secondRoundId) + "/rewrite"), 409)
                .path("error");
        assertThat(noReview.path("code").asText()).isEqualTo("PREVIOUS_REVIEW_REQUIRED");

        JsonNode firstRound = perform(post(reverseUrl(projectId, firstRoundId) + "/rewrite"), 409)
                .path("error");
        assertThat(firstRound.path("code").asText())
                .isEqualTo("REVERSE_ACTION_NOT_APPLICABLE");

        enableAi();
        createQa(projectId, firstRoundId, "question", "answer");
        aiStub.setContent("round1 review content");
        perform(post("/api/v1/projects/" + projectId + "/rounds/" + firstRoundId
                + "/review/generate"), 200);

        JsonNode afterReview = getReverse(projectId, secondRoundId);
        assertThat(afterReview.path("canRewrite").asBoolean()).isTrue();
        assertThat(afterReview.path("previousReviewAvailable").asBoolean()).isTrue();

        aiStub.setContent("- rewritten question one\n- rewritten question two");
        JsonNode rewritten = perform(post(reverseUrl(projectId, secondRoundId) + "/rewrite"), 200)
                .path("data").path("items");
        assertThat(rewritten.size()).isEqualTo(2);
        assertThat(rewritten.get(0).path("content").asText())
                .isEqualTo("rewritten question one");
        assertThat(aiStub.lastRequestBody()).contains("previous reverse question");
        assertThat(aiStub.lastRequestBody()).contains("round1 review content");
        assertThat(aiRecordCount(projectId, "reverse_question_rewrite")).isEqualTo(1);

        // AI 结果不落库
        assertThat(getReverse(projectId, secondRoundId).path("items").isEmpty()).isTrue();

        perform(put(reverseUrl(projectId, secondRoundId)).contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of("items",
                        List.of(item("rewritten question one", null, 0),
                                item("rewritten question two", null, 1))))), 200);
        assertThat(getReverse(projectId, secondRoundId).path("items").size()).isEqualTo(2);
        assertThat(getReverse(projectId, firstRoundId).path("items").get(0).path("content").asText())
                .isEqualTo("previous reverse question");

        disableAi();
        JsonNode aiError = perform(post(reverseUrl(projectId, secondRoundId) + "/rewrite"), 409)
                .path("error");
        assertThat(aiError.path("code").asText()).isEqualTo("AI_NOT_CONFIGURED");
    }

    @Test
    void aiParseFailureReturnsProviderErrorWithoutWritingRecords() throws Exception {
        long projectId = createProject("Acme", "Java Engineer");
        long roundId = createRound(projectId, "First", "2026-12-01", 60);
        enableAi();
        aiStub.setContent("   ");

        JsonNode error = perform(post(reverseUrl(projectId, roundId) + "/candidates"), 502)
                .path("error");
        assertThat(error.path("code").asText()).isEqualTo("AI_PROVIDER_ERROR");
        assertThat(aiRecordCount(projectId, "reverse_question_initial")).isZero();
    }

    @Test
    void reverseQuestionOperationsOnMissingRoundReturn404() throws Exception {
        long projectId = createProject("Acme", "Java Engineer");
        perform(get(reverseUrl(projectId, 999999)), 404);
        perform(put(reverseUrl(projectId, 999999)).contentType(JSON)
                .content("{\"items\":[]}"), 404);
        perform(post(reverseUrl(projectId, 999999) + "/candidates"), 404);
        perform(post(reverseUrl(projectId, 999999) + "/rewrite"), 404);
        perform(get(reverseUrl(999999, 1)), 404);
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

    private long createRound(long projectId, String name, String date, int duration)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("interviewDate", date);
        body.put("plannedDurationMinutes", duration);
        return perform(post("/api/v1/projects/" + projectId + "/rounds")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(body)), 201)
                .path("data").path("id").asLong();
    }

    private void createQa(long projectId, long roundId, String question, String answer)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("questionText", question);
        body.put("answerText", answer);
        perform(post("/api/v1/projects/" + projectId + "/rounds/" + roundId + "/qa-items")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(body)), 201);
    }

    private void enableAi() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("endpoint", aiStub.endpoint());
        body.put("apiKey", "test-key");
        body.put("model", "deepseek-chat");
        body.put("enabled", true);
        perform(put("/api/v1/settings/ai").contentType(JSON)
                .content(objectMapper.writeValueAsString(body)), 200);
    }

    private void disableAi() throws Exception {
        perform(put("/api/v1/settings/ai").contentType(JSON)
                .content("{\"enabled\":false}"), 200);
    }

    private JsonNode getReverse(long projectId, long roundId) throws Exception {
        return perform(get(reverseUrl(projectId, roundId)), 200).path("data");
    }

    private String reverseUrl(long projectId, long roundId) {
        return "/api/v1/projects/" + projectId + "/rounds/" + roundId + "/reverse-questions";
    }

    private Map<String, Object> item(String content, String note, int sortOrder) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("content", content);
        if (note != null) {
            item.put("note", note);
        }
        item.put("sortOrder", sortOrder);
        return item;
    }

    private int aiRecordCount(long projectId, String sceneType) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM project_ai_record WHERE project_id = ? AND scene_type = ?",
                Integer.class, projectId, sceneType);
        return count == null ? 0 : count;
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
