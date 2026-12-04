package com.jobflow.selfintro;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.sun.net.httpserver.HttpServer;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * M2 自我介绍与附件、S2 AI 配置与任务接口的集成测试。
 *
 * <p>AI 调用通过本地 HTTP stub 模拟 DeepSeek/OpenAI 兼容响应。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class M2S2ApiIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;
    private static final ObjectMapper STUB_MAPPER = new ObjectMapper();
    private static final AtomicInteger STUB_STATUS = new AtomicInteger(200);
    private static final AtomicReference<String> STUB_CONTENT =
            new AtomicReference<>("stub result");
    private static final AtomicReference<String> STUB_AUTHORIZATION = new AtomicReference<>();

    private static HttpServer stubServer;
    private static int stubPort;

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
    static void startStubServer() throws IOException {
        stubServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stubServer.createContext("/v1/chat/completions", exchange -> {
            STUB_AUTHORIZATION.set(exchange.getRequestHeaders().getFirst("Authorization"));
            int status = STUB_STATUS.get();
            String body;
            if (status == 200) {
                ObjectNode root = STUB_MAPPER.createObjectNode();
                ArrayNode choices = root.putArray("choices");
                ObjectNode choice = choices.addObject();
                choice.put("index", 0);
                choice.putObject("message")
                        .put("role", "assistant")
                        .put("content", STUB_CONTENT.get());
                body = root.toString();
            }
            else {
                ObjectNode root = STUB_MAPPER.createObjectNode();
                root.putObject("error").put("message", "stub failure");
                body = root.toString();
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        });
        stubServer.start();
        stubPort = stubServer.getAddress().getPort();
    }

    @AfterAll
    static void stopStubServer() {
        if (stubServer != null) {
            stubServer.stop(0);
        }
    }

    @BeforeEach
    void cleanDatabase() {
        STUB_STATUS.set(200);
        STUB_CONTENT.set("stub result");
        STUB_AUTHORIZATION.set(null);
        jdbcTemplate.update("DELETE FROM ai_task");
        jdbcTemplate.update("DELETE FROM project_ai_record");
        jdbcTemplate.update("DELETE FROM project_attachment");
        jdbcTemplate.update("DELETE FROM project_self_intro");
        jdbcTemplate.update("DELETE FROM ai_config");
        jdbcTemplate.update("DELETE FROM project_round");
        jdbcTemplate.update("DELETE FROM project");
    }

    // ------------------------------------------------------------------
    // M2-01 / M2-02
    // ------------------------------------------------------------------

    @Test
    void selfIntroDefaultsAndFinalRoundTrip() throws Exception {
        long projectId = createProject("Acme", "Java Engineer").path("project").path("id").asLong();

        JsonNode intro = perform(get(selfIntroUrl(projectId)), 200).path("data");
        assertThat(intro.path("draftStatus").asText()).isEqualTo("not_generated");
        assertThat(intro.path("finalContent").isNull()).isTrue();
        assertThat(intro.path("pendingContent").isNull()).isTrue();
        assertThat(intro.path("attachments").isEmpty()).isTrue();
        assertThat(intro.path("draftTaskId").isNull()).isTrue();

        JsonNode saved = perform(put(selfIntroUrl(projectId) + "/final")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "My final intro"))), 200)
                .path("data");
        assertThat(saved.path("finalContent").asText()).isEqualTo("My final intro");

        perform(put(selfIntroUrl(projectId) + "/final")
                .contentType(JSON)
                .content("{\"content\":\"   \"}"), 400);
        perform(get(selfIntroUrl(999999)), 404);
    }

    // ------------------------------------------------------------------
    // M2-03 / M2-06 / M2-07
    // ------------------------------------------------------------------

    @Test
    void pendingEditAdoptAndDiscard() throws Exception {
        enableAi();
        STUB_CONTENT.set("initial intro");
        long projectId = createProject("Acme", "Java Engineer").path("project").path("id").asLong();
        JsonNode task = requestInitialDraft(projectId, false);
        awaitTask(task.path("id").asLong());

        JsonNode edited = perform(put(selfIntroUrl(projectId) + "/pending")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "edited pending"))), 200)
                .path("data");
        assertThat(edited.path("pendingContent").asText()).isEqualTo("edited pending");
        assertThat(edited.path("pendingSource").asText()).isEqualTo("initial");

        JsonNode adopted = perform(post(selfIntroUrl(projectId) + "/adopt"), 200).path("data");
        assertThat(adopted.path("finalContent").asText()).isEqualTo("edited pending");
        assertThat(adopted.path("pendingContent").isNull()).isTrue();
        assertThat(adopted.path("draftStatus").asText()).isEqualTo("none");

        perform(put(selfIntroUrl(projectId) + "/pending")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "no pending"))), 409);

        STUB_CONTENT.set("rewritten intro");
        perform(post(selfIntroUrl(projectId) + "/rewrite")
                .contentType(JSON)
                .content("{\"overwritePending\":true}"), 200);
        JsonNode discarded = perform(delete(selfIntroUrl(projectId) + "/pending"), 200).path("data");
        assertThat(discarded.path("pendingContent").isNull()).isTrue();
        perform(delete(selfIntroUrl(projectId) + "/pending"), 409);
    }

    // ------------------------------------------------------------------
    // M2-04 / S2-04 / M5
    // ------------------------------------------------------------------

    @Test
    void initialDraftRunsAsyncAndWritesAiRecord() throws Exception {
        enableAi();
        STUB_CONTENT.set("AI generated self intro");
        long projectId = createProject("Acme", "Java Engineer").path("project").path("id").asLong();

        JsonNode task = requestInitialDraft(projectId, false);
        assertThat(task.path("taskType").asText()).isEqualTo("self_intro_initial");
        assertThat(task.path("id").asLong()).isPositive();

        JsonNode finished = awaitTask(task.path("id").asLong());
        assertThat(finished.path("status").asText()).isEqualTo("succeeded");

        JsonNode intro = perform(get(selfIntroUrl(projectId)), 200).path("data");
        assertThat(intro.path("pendingContent").asText()).isEqualTo("AI generated self intro");
        assertThat(intro.path("pendingSource").asText()).isEqualTo("initial");
        assertThat(intro.path("draftStatus").asText()).isEqualTo("generated");

        JsonNode overview = perform(get("/api/v1/projects/" + projectId + "/overview"), 200)
                .path("data");
        assertThat(overview.path("aiRecord").path("count").asLong()).isEqualTo(1);
        assertThat(overview.path("selfIntro").path("hasPending").asBoolean()).isTrue();

        Integer records = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM project_ai_record WHERE project_id = ? AND scene_type = ?",
                Integer.class, projectId, "self_intro_initial");
        assertThat(records).isEqualTo(1);
    }

    @Test
    void initialDraftValidatesFinalPendingAndAiConfiguration() throws Exception {
        enableAi();
        STUB_CONTENT.set("initial intro");
        long projectId = createProject("Acme", "Java Engineer").path("project").path("id").asLong();

        JsonNode firstTask = requestInitialDraft(projectId, false);
        awaitTask(firstTask.path("id").asLong());

        JsonNode pendingError = perform(post(selfIntroUrl(projectId) + "/initial-draft")
                .contentType(JSON)
                .content("{\"overwritePending\":false}"), 409).path("error");
        assertThat(pendingError.path("code").asText())
                .isEqualTo("PENDING_OVERWRITE_CONFIRMATION_REQUIRED");

        JsonNode overwriteTask = requestInitialDraft(projectId, true);
        awaitTask(overwriteTask.path("id").asLong());

        perform(post(selfIntroUrl(projectId) + "/adopt"), 200);
        JsonNode finalError = perform(post(selfIntroUrl(projectId) + "/initial-draft")
                .contentType(JSON)
                .content("{\"overwritePending\":false}"), 409).path("error");
        assertThat(finalError.path("code").asText()).isEqualTo("SELF_INTRO_FINAL_EXISTS");

        disableAi();
        long otherProject = createProject("Beta", "Backend").path("project").path("id").asLong();
        JsonNode aiError = perform(post(selfIntroUrl(otherProject) + "/initial-draft")
                .contentType(JSON)
                .content("{\"overwritePending\":false}"), 409).path("error");
        assertThat(aiError.path("code").asText()).isEqualTo("AI_NOT_CONFIGURED");
    }

    // ------------------------------------------------------------------
    // M2-05
    // ------------------------------------------------------------------

    @Test
    void rewriteRequiresFinalAndWritesRewritePending() throws Exception {
        enableAi();
        long projectId = createProject("Acme", "Java Engineer").path("project").path("id").asLong();

        JsonNode noFinal = perform(post(selfIntroUrl(projectId) + "/rewrite")
                .contentType(JSON)
                .content("{\"overwritePending\":false}"), 409).path("error");
        assertThat(noFinal.path("code").asText()).isEqualTo("SELF_INTRO_FINAL_REQUIRED");

        perform(put(selfIntroUrl(projectId) + "/final")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", "base intro"))), 200);

        STUB_CONTENT.set("rewritten from base");
        JsonNode rewritten = perform(post(selfIntroUrl(projectId) + "/rewrite")
                .contentType(JSON)
                .content("{\"overwritePending\":false}"), 200).path("data");
        assertThat(rewritten.path("finalContent").asText()).isEqualTo("base intro");
        assertThat(rewritten.path("pendingContent").asText()).isEqualTo("rewritten from base");
        assertThat(rewritten.path("pendingSource").asText()).isEqualTo("rewrite");

        JsonNode pendingError = perform(post(selfIntroUrl(projectId) + "/rewrite")
                .contentType(JSON)
                .content("{\"overwritePending\":false}"), 409).path("error");
        assertThat(pendingError.path("code").asText())
                .isEqualTo("PENDING_OVERWRITE_CONFIRMATION_REQUIRED");

        STUB_CONTENT.set("rewritten again");
        JsonNode overwritten = perform(post(selfIntroUrl(projectId) + "/rewrite")
                .contentType(JSON)
                .content("{\"overwritePending\":true}"), 200).path("data");
        assertThat(overwritten.path("pendingContent").asText()).isEqualTo("rewritten again");

        disableAi();
        JsonNode aiError = perform(post(selfIntroUrl(projectId) + "/rewrite")
                .contentType(JSON)
                .content("{\"overwritePending\":true}"), 409).path("error");
        assertThat(aiError.path("code").asText()).isEqualTo("AI_NOT_CONFIGURED");
    }

    // ------------------------------------------------------------------
    // M2-08 / M2-09 / M2-10
    // ------------------------------------------------------------------

    @Test
    void attachmentsUploadDownloadAndDelete() throws Exception {
        long projectId = createProject("Acme", "Java Engineer").path("project").path("id").asLong();
        byte[] content = "word-file-content".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("file", "自我介绍.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", content);

        MvcResult uploadResult = mockMvc.perform(
                        multipart("/api/v1/projects/" + projectId + "/attachments").file(file))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode attachment = readBody(uploadResult).path("data");
        assertThat(attachment.path("originalName").asText()).isEqualTo("自我介绍.docx");
        assertThat(attachment.path("fileSizeBytes").asLong()).isEqualTo(content.length);
        String downloadUrl = attachment.path("downloadUrl").asText();
        assertThat(downloadUrl).contains("/attachments/");

        MvcResult downloadResult = mockMvc.perform(get(downloadUrl))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(downloadResult.getResponse().getContentAsByteArray()).isEqualTo(content);
        assertThat(downloadResult.getResponse().getHeader("Content-Disposition"))
                .contains("attachment");

        JsonNode intro = perform(get(selfIntroUrl(projectId)), 200).path("data");
        assertThat(intro.path("attachments").size()).isEqualTo(1);

        MockMultipartFile textFile = new MockMultipartFile("file", "note.txt",
                MediaType.TEXT_PLAIN_VALUE, "text".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/projects/" + projectId + "/attachments").file(textFile))
                .andExpect(status().isUnsupportedMediaType());

        MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.docx",
                "application/octet-stream", new byte[0]);
        mockMvc.perform(multipart("/api/v1/projects/" + projectId + "/attachments").file(emptyFile))
                .andExpect(status().isBadRequest());

        perform(delete("/api/v1/projects/" + projectId + "/attachments/"
                + attachment.path("id").asLong()), 200);
        perform(get(downloadUrl), 404);
        JsonNode afterDelete = perform(get(selfIntroUrl(projectId)), 200).path("data");
        assertThat(afterDelete.path("attachments").isEmpty()).isTrue();

        MockMultipartFile missingProjectFile = new MockMultipartFile("file", "a.docx",
                "application/octet-stream", content);
        mockMvc.perform(multipart("/api/v1/projects/999999/attachments").file(missingProjectFile))
                .andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------
    // S2-01 / S2-02
    // ------------------------------------------------------------------

    @Test
    void aiConfigDefaultsPersistAndValidate() throws Exception {
        JsonNode defaultConfig = perform(get("/api/v1/settings/ai"), 200).path("data");
        assertThat(defaultConfig.path("configured").asBoolean()).isFalse();
        assertThat(defaultConfig.path("enabled").asBoolean()).isFalse();
        assertThat(defaultConfig.path("hasApiKey").asBoolean()).isFalse();
        assertThat(defaultConfig.path("lastTestStatus").asText()).isEqualTo("not_tested");
        assertThat(defaultConfig.has("apiKey")).isFalse();

        Map<String, Object> invalid = new LinkedHashMap<>();
        invalid.put("enabled", true);
        JsonNode invalidError = perform(put("/api/v1/settings/ai")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(invalid)), 400).path("error");
        assertThat(invalidError.path("code").asText()).isEqualTo("AI_CONFIG_INVALID");

        Map<String, Object> partial = new LinkedHashMap<>();
        partial.put("endpoint", "http://127.0.0.1:" + stubPort + "/v1");
        partial.put("model", "deepseek-chat");
        partial.put("enabled", false);
        JsonNode partialConfig = perform(put("/api/v1/settings/ai")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(partial)), 200).path("data");
        assertThat(partialConfig.path("endpoint").asText())
                .isEqualTo("http://127.0.0.1:" + stubPort + "/v1");
        assertThat(partialConfig.path("configured").asBoolean()).isFalse();
        assertThat(partialConfig.path("hasApiKey").asBoolean()).isFalse();

        Map<String, Object> complete = new LinkedHashMap<>(partial);
        complete.put("apiKey", "test-key");
        complete.put("enabled", true);
        JsonNode configured = perform(put("/api/v1/settings/ai")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(complete)), 200).path("data");
        assertThat(configured.path("configured").asBoolean()).isTrue();
        assertThat(configured.path("hasApiKey").asBoolean()).isTrue();
        assertThat(configured.has("apiKey")).isFalse();

        JsonNode persisted = perform(get("/api/v1/settings/ai"), 200).path("data");
        assertThat(persisted.path("configured").asBoolean()).isTrue();
        assertThat(persisted.path("model").asText()).isEqualTo("deepseek-chat");

        Map<String, Object> conflicting = new LinkedHashMap<>(complete);
        conflicting.put("clearApiKey", true);
        JsonNode conflictError = perform(put("/api/v1/settings/ai")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(conflicting)), 400).path("error");
        assertThat(conflictError.path("code").asText()).isEqualTo("AI_CONFIG_INVALID");

        Map<String, Object> cleared = new LinkedHashMap<>();
        cleared.put("enabled", false);
        cleared.put("clearApiKey", true);
        JsonNode clearedConfig = perform(put("/api/v1/settings/ai")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(cleared)), 200).path("data");
        assertThat(clearedConfig.path("hasApiKey").asBoolean()).isFalse();
        assertThat(clearedConfig.path("configured").asBoolean()).isFalse();
    }

    // ------------------------------------------------------------------
    // S2-03
    // ------------------------------------------------------------------

    @Test
    void aiConfigTestConnectionSuccessAndFailure() throws Exception {
        JsonNode notConfigured = perform(post("/api/v1/settings/ai/test"), 409).path("error");
        assertThat(notConfigured.path("code").asText()).isEqualTo("AI_NOT_CONFIGURED");

        enableAi();
        JsonNode success = perform(post("/api/v1/settings/ai/test"), 200).path("data");
        assertThat(success.path("connected").asBoolean()).isTrue();
        assertThat(STUB_AUTHORIZATION.get()).isEqualTo("Bearer test-key");

        JsonNode configAfterSuccess = perform(get("/api/v1/settings/ai"), 200).path("data");
        assertThat(configAfterSuccess.path("lastTestStatus").asText()).isEqualTo("success");

        STUB_STATUS.set(401);
        JsonNode failure = perform(post("/api/v1/settings/ai/test"), 200).path("data");
        assertThat(failure.path("connected").asBoolean()).isFalse();
        assertThat(failure.path("errorCode").asText()).isEqualTo("AI_PROVIDER_ERROR");
        assertThat(failure.path("message").asText()).contains("鉴权");

        JsonNode configAfterFailure = perform(get("/api/v1/settings/ai"), 200).path("data");
        assertThat(configAfterFailure.path("lastTestStatus").asText()).isEqualTo("failed");
    }

    // ------------------------------------------------------------------
    // S2-04 / S2-05
    // ------------------------------------------------------------------

    @Test
    void aiTaskFailureAndRetry() throws Exception {
        enableAi();
        STUB_STATUS.set(500);
        long projectId = createProject("Acme", "Java Engineer").path("project").path("id").asLong();

        JsonNode task = requestInitialDraft(projectId, false);
        long failedTaskId = task.path("id").asLong();
        JsonNode failed = awaitTask(failedTaskId);
        assertThat(failed.path("status").asText()).isEqualTo("failed");
        assertThat(failed.path("errorCode").asText()).isNotBlank();

        JsonNode failedIntro = perform(get(selfIntroUrl(projectId)), 200).path("data");
        assertThat(failedIntro.path("draftStatus").asText()).isEqualTo("failed");

        STUB_STATUS.set(200);
        STUB_CONTENT.set("retry generated intro");
        MvcResult retryResult = mockMvc.perform(
                        post("/api/v1/ai-tasks/" + failedTaskId + "/retry"))
                .andExpect(status().isAccepted())
                .andReturn();
        JsonNode retried = readBody(retryResult).path("data");
        assertThat(retried.path("id").asLong()).isNotEqualTo(failedTaskId);
        JsonNode retriedFinished = awaitTask(retried.path("id").asLong());
        assertThat(retriedFinished.path("status").asText()).isEqualTo("succeeded");

        JsonNode intro = perform(get(selfIntroUrl(projectId)), 200).path("data");
        assertThat(intro.path("pendingContent").asText()).isEqualTo("retry generated intro");

        JsonNode notRetryable = perform(post("/api/v1/ai-tasks/"
                + retried.path("id").asLong() + "/retry"), 409).path("error");
        assertThat(notRetryable.path("code").asText()).isEqualTo("AI_TASK_NOT_RETRYABLE");

        perform(get("/api/v1/ai-tasks/999999"), 404);

        disableAi();
        JsonNode aiError = perform(post("/api/v1/ai-tasks/" + failedTaskId + "/retry"), 409)
                .path("error");
        assertThat(aiError.path("code").asText()).isEqualTo("AI_NOT_CONFIGURED");
    }

    // ------------------------------------------------------------------
    // M1-02 联动：非首个项目自动生成初稿
    // ------------------------------------------------------------------

    @Test
    void secondProjectAutoTriggersInitialDraft() throws Exception {
        enableAi();
        STUB_CONTENT.set("auto generated intro");

        JsonNode first = createProject("Acme", "Java Engineer");
        long firstId = first.path("project").path("id").asLong();
        assertThat(first.path("selfIntroDraftTaskId").isNull()).isTrue();
        JsonNode firstIntro = perform(get(selfIntroUrl(firstId)), 200).path("data");
        assertThat(firstIntro.path("draftStatus").asText()).isEqualTo("none");

        JsonNode second = createProject("Beta", "Backend Engineer");
        long secondId = second.path("project").path("id").asLong();
        assertThat(second.path("selfIntroDraftTaskId").isNull()).isFalse();

        awaitTask(second.path("selfIntroDraftTaskId").asLong());
        JsonNode secondIntro = perform(get(selfIntroUrl(secondId)), 200).path("data");
        assertThat(secondIntro.path("pendingContent").asText()).isEqualTo("auto generated intro");
        assertThat(secondIntro.path("draftStatus").asText()).isEqualTo("generated");

        JsonNode firstIntroAfter = perform(get(selfIntroUrl(firstId)), 200).path("data");
        assertThat(firstIntroAfter.path("draftStatus").asText()).isEqualTo("none");
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private void enableAi() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("endpoint", "http://127.0.0.1:" + stubPort + "/v1");
        body.put("apiKey", "test-key");
        body.put("model", "deepseek-chat");
        body.put("enabled", true);
        perform(put("/api/v1/settings/ai")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(body)), 200);
    }

    private void disableAi() throws Exception {
        perform(put("/api/v1/settings/ai")
                .contentType(JSON)
                .content("{\"enabled\":false}"), 200);
    }

    private JsonNode createProject(String companyName, String jobTitle) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("projectType", "company_interview");
        body.put("companyName", companyName);
        body.put("jobTitle", jobTitle);
        body.put("jobDescription", "Java backend development");
        JsonNode response = perform(post("/api/v1/projects")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(body)), 201);
        return response.path("data");
    }

    private JsonNode requestInitialDraft(long projectId, boolean overwrite) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("overwritePending", overwrite));
        MvcResult result = mockMvc.perform(post(selfIntroUrl(projectId) + "/initial-draft")
                        .contentType(JSON)
                        .content(body))
                .andExpect(status().isAccepted())
                .andReturn();
        return readBody(result).path("data");
    }

    private JsonNode awaitTask(long taskId) throws Exception {
        long deadline = System.currentTimeMillis() + Duration.ofSeconds(20).toMillis();
        JsonNode last = null;
        while (System.currentTimeMillis() < deadline) {
            last = perform(get("/api/v1/ai-tasks/" + taskId), 200).path("data");
            String status = last.path("status").asText();
            if (Set.of("succeeded", "failed", "interrupted").contains(status)) {
                return last;
            }
            Thread.sleep(150);
        }
        throw new AssertionError("AI task did not finish in time: " + taskId + " last=" + last);
    }

    private String selfIntroUrl(long projectId) {
        return "/api/v1/projects/" + projectId + "/self-intro";
    }

    private JsonNode perform(MockHttpServletRequestBuilder request, int expectedStatus)
            throws Exception {
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().is(expectedStatus))
                .andReturn();
        return readBody(result);
    }

    private JsonNode readBody(MvcResult result) throws Exception {
        return objectMapper.readTree(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }
}
