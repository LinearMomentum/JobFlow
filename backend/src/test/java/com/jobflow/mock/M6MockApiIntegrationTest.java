package com.jobflow.mock;

import java.nio.charset.StandardCharsets;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class M6MockApiIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;
    private static final String BASE = "/api/v1/mock-sessions";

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
        jdbcTemplate.update("DELETE FROM mock_feedback");
        jdbcTemplate.update("DELETE FROM mock_report");
        jdbcTemplate.update("DELETE FROM mock_message");
        jdbcTemplate.update("DELETE FROM mock_session");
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
    void startRequiresSavedReviewAndAi() throws Exception {
        assertThat(perform(get(BASE), 200).path("data").path("items").isEmpty()).isTrue();

        JsonNode noReview = perform(post(BASE), 409).path("error");
        assertThat(noReview.path("code").asText()).isEqualTo("MOCK_REVIEWS_REQUIRED");

        long projectId = createProject();
        long roundId = createRound(projectId);
        insertReview(roundId, "review content");

        JsonNode noAi = perform(post(BASE), 409).path("error");
        assertThat(noAi.path("code").asText()).isEqualTo("AI_NOT_CONFIGURED");

        enableAi();
        JsonNode created = perform(post(BASE), 201).path("data");
        assertThat(created.path("status").asText()).isEqualTo("in_progress");
        assertThat(created.path("answeredCount").asInt()).isZero();
        assertThat(created.path("feedbackStatus").asText()).isEqualTo("not_started");
        assertThat(created.path("reportStatus").asText()).isEqualTo("not_started");

        long sessionId = created.path("id").asLong();
        JsonNode list = perform(get(BASE), 200).path("data");
        assertThat(list.path("total").asInt()).isEqualTo(1);
        assertThat(list.path("items").get(0).path("id").asLong()).isEqualTo(sessionId);

        assertThat(perform(get(BASE + "?status=in_progress"), 200)
                .path("data").path("total").asInt()).isEqualTo(1);
        assertThat(perform(get(BASE + "?status=ended"), 200)
                .path("data").path("total").asInt()).isZero();
        assertThat(perform(get(BASE + "?status=unknown"), 400)
                .path("error").path("code").asText()).isEqualTo("VALIDATION_ERROR");

        JsonNode detail = perform(get(BASE + "/" + sessionId), 200).path("data");
        assertThat(detail.path("messages").isEmpty()).isTrue();
        assertThat(detail.path("feedback").isNull()).isTrue();
        assertThat(detail.path("report").isNull()).isTrue();
        assertThat(detail.path("feedbackTaskId").isNull()).isTrue();

        perform(get(BASE + "/999999"), 404);
        perform(get(BASE + "?pageSize=101"), 400);
    }

    @Test
    void questionAnswerFlowAndOrdering() throws Exception {
        long sessionId = createSessionWithReview();

        JsonNode outOfOrder = perform(post(BASE + "/" + sessionId + "/answers")
                .contentType(JSON).content("{\"answerText\":\"answer without question\"}"), 409)
                .path("error");
        assertThat(outOfOrder.path("code").asText()).isEqualTo("MOCK_ANSWER_OUT_OF_ORDER");

        aiStub.setContent("最初の質問です。これまでの経験を教えてください。");
        JsonNode question1 = perform(post(BASE + "/" + sessionId + "/questions"), 200)
                .path("data");
        assertThat(question1.path("messageType").asText()).isEqualTo("question");
        assertThat(question1.path("sortOrder").asInt()).isEqualTo(1);
        assertThat(aiStub.lastRequestBody()).contains("review content");

        JsonNode pending = perform(post(BASE + "/" + sessionId + "/questions"), 409)
                .path("error");
        assertThat(pending.path("code").asText()).isEqualTo("MOCK_QUESTION_ALREADY_PENDING");

        JsonNode answer1 = perform(post(BASE + "/" + sessionId + "/answers")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(
                        Map.of("answerText", "バックエンド開発の経験があります"))), 201)
                .path("data");
        assertThat(answer1.path("messageType").asText()).isEqualTo("answer");
        assertThat(answer1.path("sortOrder").asInt()).isEqualTo(2);

        JsonNode answerAgain = perform(post(BASE + "/" + sessionId + "/answers")
                .contentType(JSON).content("{\"answerText\":\"duplicate\"}"), 409)
                .path("error");
        assertThat(answerAgain.path("code").asText()).isEqualTo("MOCK_ANSWER_OUT_OF_ORDER");

        aiStub.setContent("次に、チームでの課題解決経験を教えてください。");
        JsonNode question2 = perform(post(BASE + "/" + sessionId + "/questions"), 200)
                .path("data");
        assertThat(question2.path("sortOrder").asInt()).isEqualTo(3);
        assertThat(aiStub.lastRequestBody()).contains("バックエンド開発の経験があります");

        JsonNode detail = perform(get(BASE + "/" + sessionId), 200).path("data");
        assertThat(detail.path("messages").size()).isEqualTo(3);
        assertThat(detail.path("answeredCount").asInt()).isEqualTo(1);

        perform(post(BASE + "/" + sessionId + "/answers")
                .contentType(JSON).content("{\"answerText\":\"\"}"), 400);

        aiStub.setContent("feedback");
        JsonNode ended = perform(post(BASE + "/" + sessionId + "/end"), 202).path("data");
        assertThat(ended.path("session").path("status").asText()).isEqualTo("ended");
        assertThat(ended.path("feedbackTaskId").asLong()).isPositive();
        assertThat(ended.path("noticeCode").isNull()).isTrue();
        awaitSessionGenerated(sessionId);

        perform(post(BASE + "/" + sessionId + "/answers")
                .contentType(JSON).content("{\"answerText\":\"late\"}"), 409);
        perform(post(BASE + "/" + sessionId + "/questions"), 409);
        perform(post(BASE + "/" + sessionId + "/end"), 409);
    }

    @Test
    void zeroAnswerEndPersistsGenericTexts() throws Exception {
        long sessionId = createSessionWithReview();

        JsonNode ended = perform(post(BASE + "/" + sessionId + "/end"), 200).path("data");
        assertThat(ended.path("noticeCode").asText()).isEqualTo("ZERO_ANSWER_SESSION");
        assertThat(ended.path("feedbackTaskId").isNull()).isTrue();
        assertThat(ended.path("session").path("feedbackStatus").asText())
                .isEqualTo("generated");
        assertThat(ended.path("session").path("reportStatus").asText())
                .isEqualTo("generated");
        assertThat(ended.path("session").path("answeredCount").asInt()).isZero();

        JsonNode detail = perform(get(BASE + "/" + sessionId), 200).path("data");
        assertThat(detail.path("feedback").path("content").asText())
                .isEqualTo("本次模拟面试未作答，暂无有效点评。");
        assertThat(detail.path("report").path("content").asText())
                .isEqualTo("本次模拟面试未作答，未生成总结报告。");
        assertThat(detail.path("feedbackTaskId").isNull()).isTrue();
        assertThat(count("SELECT count(*) FROM ai_task WHERE target_id = ?", sessionId)).isZero();

        perform(post(BASE + "/" + sessionId + "/end"), 409);
        JsonNode translation = perform(post(BASE + "/" + sessionId + "/translations"), 409)
                .path("error");
        assertThat(translation.path("code").asText()).isEqualTo("MOCK_ANSWER_REQUIRED");
    }

    @Test
    void feedbackAndReportGenerationEditingAndTranslation() throws Exception {
        long sessionId = createSessionWithReview();
        aiStub.setContent("質問です。");
        perform(post(BASE + "/" + sessionId + "/questions"), 200);
        perform(post(BASE + "/" + sessionId + "/answers")
                .contentType(JSON).content("{\"answerText\":\"回答です\"}"), 201);

        aiStub.setContent("面接の点评です。");
        JsonNode ended = perform(post(BASE + "/" + sessionId + "/end"), 202).path("data");
        long feedbackTaskId = ended.path("feedbackTaskId").asLong();
        assertThat(feedbackTaskId).isPositive();

        JsonNode detail = awaitSessionGenerated(sessionId);
        assertThat(detail.path("feedback").path("content").asText()).isEqualTo("面接の点评です。");
        assertThat(detail.path("report").path("content").asText()).isEqualTo("面接の点评です。");
        assertThat(detail.path("reportTaskId").asLong()).isPositive();
        assertThat(ended.path("session").path("feedbackStatus").asText())
                .isEqualTo("generating");
        assertThat(count("SELECT count(*) FROM ai_task WHERE target_id = ? AND task_type = 'mock_feedback'",
                sessionId)).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM ai_task WHERE target_id = ? AND task_type = 'mock_report'",
                sessionId)).isEqualTo(1);

        String feedbackGeneratedAt = jdbcTemplate.queryForObject(
                "SELECT generated_at::text FROM mock_feedback WHERE mock_session_id = ?",
                String.class, sessionId);
        JsonNode editedFeedback = perform(put(BASE + "/" + sessionId + "/feedback")
                .contentType(JSON).content("{\"content\":\"点评を編集\"}"), 200).path("data");
        assertThat(editedFeedback.path("content").asText()).isEqualTo("点评を編集");
        String feedbackGeneratedAtAfter = jdbcTemplate.queryForObject(
                "SELECT generated_at::text FROM mock_feedback WHERE mock_session_id = ?",
                String.class, sessionId);
        assertThat(feedbackGeneratedAtAfter).isEqualTo(feedbackGeneratedAt);

        JsonNode editedReport = perform(put(BASE + "/" + sessionId + "/report")
                .contentType(JSON).content("{\"content\":\"レポートを編集\"}"), 200).path("data");
        assertThat(editedReport.path("content").asText()).isEqualTo("レポートを編集");

        perform(post("/api/v1/ai-tasks/" + feedbackTaskId + "/retry"), 409);

        aiStub.setContent("""
                ### 1
                回答：私はバックエンド開発を担当してきました。
                """);
        JsonNode translated = perform(post(BASE + "/" + sessionId + "/translations"), 200)
                .path("data");
        assertThat(translated.size()).isEqualTo(2);
        JsonNode answerMessage = translated.get(1);
        assertThat(answerMessage.path("messageType").asText()).isEqualTo("answer");
        assertThat(answerMessage.path("translatedText").asText())
                .isEqualTo("私はバックエンド開発を担当してきました。");
        assertThat(translated.get(0).path("translatedText").isNull()).isTrue();

        JsonNode editedTranslation = perform(put(BASE + "/" + sessionId + "/messages/"
                + answerMessage.path("id").asLong() + "/translation")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(
                        Map.of("translatedText", "編集した日本語訳"))), 200)
                .path("data");
        assertThat(editedTranslation.path("translatedText").asText()).isEqualTo("編集した日本語訳");

        JsonNode questionTranslation = perform(put(BASE + "/" + sessionId + "/messages/"
                + translated.get(0).path("id").asLong() + "/translation")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(
                        Map.of("translatedText", "質問の翻訳"))), 409)
                .path("error");
        assertThat(questionTranslation.path("code").asText()).isEqualTo("NOT_ANSWER_MESSAGE");

        aiStub.setStatus(500);
        JsonNode parseFailure = perform(post(BASE + "/" + sessionId + "/translations"), 502)
                .path("error");
        assertThat(parseFailure.path("code").asText()).isEqualTo("AI_PROVIDER_ERROR");
        aiStub.setStatus(200);
        String translationInDb = jdbcTemplate.queryForObject(
                "SELECT translated_text FROM mock_message WHERE id = ?",
                String.class, answerMessage.path("id").asLong());
        assertThat(translationInDb).isEqualTo("編集した日本語訳");

        perform(put(BASE + "/" + sessionId + "/feedback")
                .contentType(JSON).content("{\"content\":\"\"}"), 400);
    }

    @Test
    void failedFeedbackTaskCanBeRetried() throws Exception {
        long sessionId = createSessionWithReview();
        aiStub.setContent("質問です。");
        perform(post(BASE + "/" + sessionId + "/questions"), 200);
        perform(post(BASE + "/" + sessionId + "/answers")
                .contentType(JSON).content("{\"answerText\":\"回答です\"}"), 201);

        aiStub.setStatus(500);
        JsonNode ended = perform(post(BASE + "/" + sessionId + "/end"), 202).path("data");
        long failedTaskId = ended.path("feedbackTaskId").asLong();
        JsonNode failedTask = awaitTerminalTask(failedTaskId);
        assertThat(failedTask.path("status").asText()).isEqualTo("failed");

        JsonNode failedDetail = perform(get(BASE + "/" + sessionId), 200).path("data");
        assertThat(failedDetail.path("feedbackStatus").asText()).isEqualTo("failed");
        assertThat(failedDetail.path("reportStatus").asText()).isEqualTo("not_started");
        assertThat(failedDetail.path("reportTaskId").isNull()).isTrue();

        aiStub.setStatus(200);
        aiStub.setContent("再生成した点评です。");
        JsonNode retried = perform(post("/api/v1/ai-tasks/" + failedTaskId + "/retry"), 202)
                .path("data");
        assertThat(retried.path("status").asText()).isEqualTo("pending");
        assertThat(retried.path("taskType").asText()).isEqualTo("mock_feedback");

        JsonNode detail = awaitSessionGenerated(sessionId);
        assertThat(detail.path("feedback").path("content").asText()).isEqualTo("再生成した点评です。");
        assertThat(detail.path("feedbackTaskId").asLong()).isEqualTo(retried.path("id").asLong());
    }

    @Test
    void failedReportTaskCanBeRetried() throws Exception {
        enableAi();
        long sessionId = jdbcTemplate.queryForObject("""
                INSERT INTO mock_session(status, started_at, ended_at)
                VALUES ('ended', now(), now())
                RETURNING id
                """, Long.class);
        jdbcTemplate.update("""
                INSERT INTO mock_feedback(mock_session_id, content)
                VALUES (?, '既存の点评')
                """, sessionId);
        long failedTaskId = jdbcTemplate.queryForObject("""
                INSERT INTO ai_task(task_type, target_type, target_id, status, error_code,
                    error_message, started_at, finished_at)
                VALUES ('mock_report', 'mock_session', ?, 'failed', 'AI_PROVIDER_ERROR',
                    'failed', now(), now())
                RETURNING id
                """, Long.class, sessionId);

        JsonNode detail = perform(get(BASE + "/" + sessionId), 200).path("data");
        assertThat(detail.path("reportStatus").asText()).isEqualTo("failed");
        assertThat(detail.path("reportTaskId").asLong()).isEqualTo(failedTaskId);

        aiStub.setContent("再生成したレポートです。");
        JsonNode retried = perform(post("/api/v1/ai-tasks/" + failedTaskId + "/retry"), 202)
                .path("data");
        assertThat(retried.path("taskType").asText()).isEqualTo("mock_report");

        JsonNode finished = awaitReportGenerated(sessionId);
        assertThat(finished.path("report").path("content").asText())
                .isEqualTo("再生成したレポートです。");
        assertThat(finished.path("reportTaskId").asLong()).isEqualTo(retried.path("id").asLong());
    }

    @Test
    void projectDeletionDoesNotAffectMockSession() throws Exception {
        long projectId = createProject();
        long roundId = createRound(projectId);
        insertReview(roundId, "review content");
        enableAi();
        long sessionId = perform(post(BASE), 201).path("data").path("id").asLong();

        perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/api/v1/projects/" + projectId), 200);

        JsonNode detail = perform(get(BASE + "/" + sessionId), 200).path("data");
        assertThat(detail.path("status").asText()).isEqualTo("in_progress");
        assertThat(perform(get(BASE), 200).path("data").path("total").asInt()).isEqualTo(1);
    }

    private long createSessionWithReview() throws Exception {
        long projectId = createProject();
        long roundId = createRound(projectId);
        insertReview(roundId, "review content");
        enableAi();
        return perform(post(BASE), 201).path("data").path("id").asLong();
    }

    private long createProject() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("projectType", "company_interview");
        body.put("companyName", "Acme");
        body.put("jobTitle", "Java Engineer");
        body.put("jobDescription", "Java backend development");
        return perform(post("/api/v1/projects").contentType(JSON)
                .content(objectMapper.writeValueAsString(body)), 201)
                .path("data").path("project").path("id").asLong();
    }

    private long createRound(long projectId) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "First");
        body.put("interviewDate", "2026-12-01");
        body.put("plannedDurationMinutes", 60);
        return perform(post("/api/v1/projects/" + projectId + "/rounds")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(body)), 201)
                .path("data").path("id").asLong();
    }

    private void insertReview(long roundId, String content) {
        jdbcTemplate.update("""
                INSERT INTO round_review(round_id, content)
                VALUES (?, ?)
                """, roundId, content);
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

    private JsonNode awaitTerminalTask(long taskId) throws Exception {
        JsonNode last = null;
        for (int attempt = 0; attempt < 100; attempt++) {
            last = perform(get("/api/v1/ai-tasks/" + taskId), 200).path("data");
            String status = last.path("status").asText();
            if (!"pending".equals(status) && !"running".equals(status)) {
                return last;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("AI task did not finish: " + taskId + " last=" + last);
    }

    private JsonNode awaitSessionGenerated(long sessionId) throws Exception {
        JsonNode last = null;
        for (int attempt = 0; attempt < 100; attempt++) {
            last = perform(get(BASE + "/" + sessionId), 200).path("data");
            if ("generated".equals(last.path("feedbackStatus").asText())
                    && "generated".equals(last.path("reportStatus").asText())) {
                return last;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Mock session results not generated: " + sessionId
                + " last=" + last);
    }

    private JsonNode awaitReportGenerated(long sessionId) throws Exception {
        JsonNode last = null;
        for (int attempt = 0; attempt < 100; attempt++) {
            last = perform(get(BASE + "/" + sessionId), 200).path("data");
            if ("generated".equals(last.path("reportStatus").asText())) {
                return last;
            }
            Thread.sleep(100);
        }
        throw new AssertionError("Mock report not generated: " + sessionId + " last=" + last);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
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
