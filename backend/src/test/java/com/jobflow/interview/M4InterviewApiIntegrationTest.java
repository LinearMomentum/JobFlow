package com.jobflow.interview;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class M4InterviewApiIntegrationTest {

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
    void qaCrudAndTranslationLifecycle() throws Exception {
        long projectId = createProject("Acme", "Java Engineer");
        long roundId = createRound(projectId, "First", "2026-12-01", 60);

        assertThat(perform(get(qaUrl(projectId, roundId)), 200).path("data").isEmpty()).isTrue();

        perform(post(qaUrl(projectId, roundId)).contentType(JSON)
                .content("{\"questionText\":\"q\"}"), 400);

        JsonNode qa1 = createQa(projectId, roundId, "Question one", "Answer one");
        JsonNode qa2 = createQa(projectId, roundId, "Question two", "Answer two");
        assertThat(qa1.path("sortOrder").asInt()).isZero();
        assertThat(qa2.path("sortOrder").asInt()).isEqualTo(1);
        assertThat(perform(get(qaUrl(projectId, roundId)), 200).path("data").size()).isEqualTo(2);

        enableAi();
        aiStub.setContent("""
                ### 1
                質問：質問一
                回答：回答一
                ### 2
                質問：質問二
                回答：回答二
                """);
        JsonNode translated = perform(post(translationsUrl(projectId, roundId)), 200).path("data");
        assertThat(translated.size()).isEqualTo(2);
        assertThat(translated.get(0).path("translation").path("jpQuestionText").asText())
                .isEqualTo("質問一");
        assertThat(aiRecordCount(projectId, "qa_translation")).isEqualTo(1);

        long qa1Id = qa1.path("id").asLong();
        JsonNode updatedQa = perform(put(qaUrl(projectId, roundId) + "/" + qa1Id)
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "questionText", "Question one updated",
                        "answerText", "Answer one updated",
                        "sortOrder", 0))), 200).path("data");
        assertThat(updatedQa.path("questionText").asText()).isEqualTo("Question one updated");
        assertThat(updatedQa.path("translation").path("jpAnswerText").asText())
                .isEqualTo("回答一");

        JsonNode editedTranslation = perform(put(qaUrl(projectId, roundId) + "/" + qa1Id
                + "/translation").contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "jpQuestionText", "質問一（編集）",
                        "jpAnswerText", "回答一（編集）"))), 200).path("data");
        assertThat(editedTranslation.path("translation").path("jpQuestionText").asText())
                .isEqualTo("質問一（編集）");
        assertThat(aiRecordCount(projectId, "qa_translation")).isEqualTo(1);

        JsonNode qa3 = createQa(projectId, roundId, "Question three", "Answer three");
        JsonNode translationMissing = perform(put(qaUrl(projectId, roundId) + "/"
                + qa3.path("id").asLong() + "/translation").contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "jpQuestionText", "質問",
                        "jpAnswerText", "回答"))), 409).path("error");
        assertThat(translationMissing.path("code").asText()).isEqualTo("TRANSLATION_NOT_FOUND");

        long qa2Id = qa2.path("id").asLong();
        perform(delete(qaUrl(projectId, roundId) + "/" + qa2Id), 200);
        assertThat(count("SELECT count(*) FROM qa_translation WHERE qa_item_id = ?", qa2Id)).isZero();
        assertThat(perform(get(qaUrl(projectId, roundId)), 200).path("data").size()).isEqualTo(2);

        JsonNode wrongRound = perform(put(qaUrl(projectId, roundId) + "/999999")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "questionText", "q",
                        "answerText", "a"))), 404).path("error");
        assertThat(wrongRound.path("code").asText()).isEqualTo("QA_ITEM_NOT_FOUND");
        perform(get(qaUrl(projectId, 999999)), 404);
    }

    @Test
    void reviewGenerateEditAndRoundStatusProgression() throws Exception {
        long projectId = createProject("Acme", "Java Engineer");
        long roundId = createRound(projectId, "First", "2026-12-01", 60);

        assertThat(perform(get(reviewUrl(projectId, roundId)), 200).path("data").isNull()).isTrue();

        JsonNode noQa = perform(post(reviewUrl(projectId, roundId) + "/generate"), 409)
                .path("error");
        assertThat(noQa.path("code").asText()).isEqualTo("QA_REQUIRED");

        createQa(projectId, roundId, "Question", "Answer");

        JsonNode notConfigured = perform(post(reviewUrl(projectId, roundId) + "/generate"), 409)
                .path("error");
        assertThat(notConfigured.path("code").asText()).isEqualTo("AI_NOT_CONFIGURED");

        assertThat(roundStatus(projectId, roundId)).isEqualTo("recorded");

        enableAi();
        aiStub.setContent("review v1");
        JsonNode generated = perform(post(reviewUrl(projectId, roundId) + "/generate"), 200)
                .path("data");
        assertThat(generated.path("content").asText()).isEqualTo("review v1");
        String generatedAt = generated.path("generatedAt").asText();
        assertThat(generatedAt).isNotBlank();
        String generatedAtInDb = jdbcTemplate.queryForObject(
                "SELECT generated_at::text FROM round_review WHERE round_id = ?",
                String.class, roundId);
        assertThat(aiRecordCount(projectId, "interview_review")).isEqualTo(1);
        assertThat(roundStatus(projectId, roundId)).isEqualTo("reviewed");

        JsonNode read = perform(get(reviewUrl(projectId, roundId)), 200).path("data");
        assertThat(read.path("content").asText()).isEqualTo("review v1");

        JsonNode edited = perform(put(reviewUrl(projectId, roundId)).contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "review edited"))), 200)
                .path("data");
        assertThat(edited.path("content").asText()).isEqualTo("review edited");
        String editedGeneratedAtInDb = jdbcTemplate.queryForObject(
                "SELECT generated_at::text FROM round_review WHERE round_id = ?",
                String.class, roundId);
        assertThat(editedGeneratedAtInDb).isEqualTo(generatedAtInDb);
        String latestResult = jdbcTemplate.queryForObject(
                "SELECT result_text FROM project_ai_record WHERE project_id = ? "
                        + "AND scene_type = 'interview_review' ORDER BY id DESC LIMIT 1",
                String.class, projectId);
        assertThat(latestResult).isEqualTo("review v1");

        Thread.sleep(20);
        aiStub.setContent("review v2");
        JsonNode regenerated = perform(post(reviewUrl(projectId, roundId) + "/generate"), 200)
                .path("data");
        assertThat(regenerated.path("content").asText()).isEqualTo("review v2");
        assertThat(Instant.parse(regenerated.path("generatedAt").asText()))
                .isAfterOrEqualTo(Instant.parse(generatedAt));
        assertThat(aiRecordCount(projectId, "interview_review")).isEqualTo(2);

        long secondRoundId = createRound(projectId, "Second", "2026-12-08", 60);
        assertThat(perform(get(reviewUrl(projectId, secondRoundId)), 200).path("data").isNull())
                .isTrue();
        JsonNode reviewMissing = perform(put(reviewUrl(projectId, secondRoundId))
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "edited"))), 404)
                .path("error");
        assertThat(reviewMissing.path("code").asText()).isEqualTo("REVIEW_NOT_FOUND");
    }

    @Test
    void translationFailureKeepsExistingTranslations() throws Exception {
        long projectId = createProject("Acme", "Java Engineer");
        long roundId = createRound(projectId, "First", "2026-12-01", 60);
        createQa(projectId, roundId, "q1", "a1");
        createQa(projectId, roundId, "q2", "a2");
        enableAi();
        aiStub.setContent("""
                ### 1
                質問：q1-jp
                回答：a1-jp
                ### 2
                質問：q2-jp
                回答：a2-jp
                """);
        int[] firstCount = {perform(post(translationsUrl(projectId, roundId)), 200)
                .path("data").size()};
        assertThat(firstCount[0]).isEqualTo(2);

        aiStub.setContent("""
                ### 1
                質問：only one
                回答：only one answer
                """);
        JsonNode parseError = perform(post(translationsUrl(projectId, roundId)), 502)
                .path("error");
        assertThat(parseError.path("code").asText()).isEqualTo("AI_PROVIDER_ERROR");
        assertThat(aiRecordCount(projectId, "qa_translation")).isEqualTo(1);

        JsonNode afterFailure = perform(get(qaUrl(projectId, roundId)), 200).path("data");
        assertThat(afterFailure.get(0).path("translation").path("jpQuestionText").asText())
                .isEqualTo("q1-jp");

        aiStub.setStatus(500);
        perform(post(translationsUrl(projectId, roundId)), 502);
    }

    @Test
    void reviewFailureDoesNotWriteReviewOrRecord() throws Exception {
        long projectId = createProject("Acme", "Java Engineer");
        long roundId = createRound(projectId, "First", "2026-12-01", 60);
        createQa(projectId, roundId, "q", "a");
        enableAi();
        aiStub.setStatus(500);

        JsonNode error = perform(post(reviewUrl(projectId, roundId) + "/generate"), 502)
                .path("error");
        assertThat(error.path("code").asText()).isEqualTo("AI_PROVIDER_ERROR");
        assertThat(perform(get(reviewUrl(projectId, roundId)), 200).path("data").isNull()).isTrue();
        assertThat(aiRecordCount(projectId, "interview_review")).isZero();

        aiStub.setStatus(200);
        aiStub.setContent("   ");
        perform(post(reviewUrl(projectId, roundId) + "/generate"), 502);
        assertThat(perform(get(reviewUrl(projectId, roundId)), 200).path("data").isNull()).isTrue();
    }

    @Test
    void deleteProjectCascadesInterviewData() throws Exception {
        long projectId = createProject("Acme", "Java Engineer");
        long roundId = createRound(projectId, "First", "2026-12-01", 60);
        createQa(projectId, roundId, "q", "a");
        enableAi();
        aiStub.setContent("""
                ### 1
                質問：質問
                回答：回答
                """);
        perform(post(translationsUrl(projectId, roundId)), 200);
        aiStub.setContent("review");
        perform(post(reviewUrl(projectId, roundId) + "/generate"), 200);

        perform(delete("/api/v1/projects/" + projectId), 200);

        assertThat(count("SELECT count(*) FROM qa_item WHERE round_id = ?", roundId)).isZero();
        assertThat(count("SELECT count(*) FROM qa_translation")).isZero();
        assertThat(count("SELECT count(*) FROM round_review WHERE round_id = ?", roundId)).isZero();
    }

    private String roundStatus(long projectId, long roundId) throws Exception {
        JsonNode rounds = perform(get("/api/v1/projects/" + projectId + "/rounds"), 200)
                .path("data");
        for (JsonNode round : rounds) {
            if (round.path("id").asLong() == roundId) {
                return round.path("status").asText();
            }
        }
        throw new AssertionError("Round not found: " + roundId);
    }

    private JsonNode createQa(long projectId, long roundId, String question, String answer)
            throws Exception {
        return perform(post(qaUrl(projectId, roundId)).contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "questionText", question,
                        "answerText", answer))), 201).path("data");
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

    private String qaUrl(long projectId, long roundId) {
        return "/api/v1/projects/" + projectId + "/rounds/" + roundId + "/qa-items";
    }

    private String translationsUrl(long projectId, long roundId) {
        return "/api/v1/projects/" + projectId + "/rounds/" + roundId + "/translations";
    }

    private String reviewUrl(long projectId, long roundId) {
        return "/api/v1/projects/" + projectId + "/rounds/" + roundId + "/review";
    }

    private int aiRecordCount(long projectId, String sceneType) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM project_ai_record WHERE project_id = ? AND scene_type = ?",
                Integer.class, projectId, sceneType);
        return count == null ? 0 : count;
    }

    private int count(String sql, Object... args) {
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class, args);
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
