package com.jobflow.project;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * M1 项目与轮次 11 个接口的集成测试。
 *
 * <p>使用 Testcontainers PostgreSQL + Flyway，验证真实数据库下的接口契约。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ProjectApiIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;
    private static final String PROJECTS = "/api/v1/projects";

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
        jdbcTemplate.update("DELETE FROM project_attachment");
        jdbcTemplate.update("DELETE FROM project_self_intro");
        jdbcTemplate.update("DELETE FROM ai_config");
        jdbcTemplate.update("DELETE FROM project_round");
        jdbcTemplate.update("DELETE FROM project");
    }

    // ------------------------------------------------------------------
    // API-M1-02 新建项目
    // ------------------------------------------------------------------

    @Test
    void createProject_returnsDerivedNameAndPersists() throws Exception {
        JsonNode data = createCompanyProject("Acme", "Java Engineer");

        assertThat(data.path("selfIntroDraftTaskId").isNull()).isTrue();
        JsonNode project = data.path("project");
        assertThat(project.path("projectType").asText()).isEqualTo("company_interview");
        assertThat(project.path("projectName").asText()).isEqualTo("Acme · Java Engineer");
        assertThat(project.path("roundCount").asLong()).isZero();
        assertThat(project.path("createdAt").asText()).isNotBlank();

        long projectId = project.path("id").asLong();
        JsonNode detail = perform(get(PROJECTS + "/" + projectId), 200).path("data");
        assertThat(detail.path("id").asLong()).isEqualTo(projectId);
        assertThat(detail.path("applicationPlatform").isNull()).isTrue();
        assertThat(detail.path("companyName").asText()).isEqualTo("Acme");
        assertThat(detail.path("jobTitle").asText()).isEqualTo("Java Engineer");
    }

    @Test
    void applicationPlatform_canBeCreatedEditedAndCleared() throws Exception {
        JsonNode project = perform(post(PROJECTS).contentType(JSON).content("""
                {"projectType":"company_interview","companyName":"Acme","jobTitle":"Dev",
                 "jobDescription":"Java","companyAddress":"Tokyo","applicationPlatform":" paiza "}
                """), 201).path("data").path("project");
        assertThat(project.path("applicationPlatform").asText()).isEqualTo("paiza");
        String url = PROJECTS + "/" + project.path("id").asLong();
        perform(patch(url).contentType(JSON).content("""
                {"applicationPlatform":"リクルートエージェント"}
                """), 200);
        JsonNode item = perform(get(PROJECTS), 200).path("data").path("items").get(0);
        assertThat(item.path("companyAddress").asText()).isEqualTo("Tokyo");
        assertThat(item.path("applicationPlatform").asText()).isEqualTo("リクルートエージェント");
        assertThat(item.path("companyName").asText()).isEqualTo("Acme");
        perform(patch(url).contentType(JSON).content(objectMapper.writeValueAsString(
                Map.of("applicationPlatform", "x".repeat(101)))), 400);
        perform(patch(url).contentType(JSON).content("{\"applicationPlatform\":null}"), 200);
        assertThat(perform(get(url), 200).path("data").path("applicationPlatform").isNull()).isTrue();
    }

    @Test
    void createProject_validatesConditionalFields() throws Exception {
        Map<String, Object> companyWithoutJob = new LinkedHashMap<>();
        companyWithoutJob.put("projectType", "company_interview");
        companyWithoutJob.put("companyName", "Acme");

        JsonNode error = perform(post(PROJECTS).contentType(JSON)
                .content(objectMapper.writeValueAsString(companyWithoutJob)), 400).path("error");
        assertThat(error.path("code").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(detailFields(error)).contains("jobTitle", "jobDescription");

        Map<String, Object> caseWithoutCaseInfo = new LinkedHashMap<>();
        caseWithoutCaseInfo.put("projectType", "case_interview");
        caseWithoutCaseInfo.put("companyName", "Beta");

        JsonNode caseError = perform(post(PROJECTS).contentType(JSON)
                .content(objectMapper.writeValueAsString(caseWithoutCaseInfo)), 400).path("error");
        assertThat(caseError.path("code").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(detailFields(caseError)).contains("caseTitle", "caseDescription");

        Map<String, Object> invalidType = new LinkedHashMap<>();
        invalidType.put("projectType", "intern");
        invalidType.put("companyName", "Gamma");

        perform(post(PROJECTS).contentType(JSON)
                .content(objectMapper.writeValueAsString(invalidType)), 400);
    }

    // ------------------------------------------------------------------
    // API-M1-03 / M1-04 项目详情与编辑
    // ------------------------------------------------------------------

    @Test
    void updateProject_supportsPartialUpdateAndTypeChange() throws Exception {
        long projectId = createCompanyProject("Acme", "Java Engineer").path("project").path("id").asLong();

        Map<String, Object> changeType = new LinkedHashMap<>();
        changeType.put("projectType", "case_interview");
        changeType.put("caseTitle", "Core Rewrite");
        changeType.put("caseDescription", "Legacy migration project");
        changeType.put("companyNature", null);

        JsonNode updated = perform(patch(PROJECTS + "/" + projectId).contentType(JSON)
                .content(objectMapper.writeValueAsString(changeType)), 200).path("data");
        assertThat(updated.path("projectType").asText()).isEqualTo("case_interview");
        assertThat(updated.path("projectName").asText()).isEqualTo("Acme · Core Rewrite");
        assertThat(updated.path("companyNature").isNull()).isTrue();
        // 旧类型字段保留
        assertThat(updated.path("jobTitle").asText()).isEqualTo("Java Engineer");
        assertThat(updated.path("jobDescription").asText()).isEqualTo("Java backend development");

        Map<String, Object> partial = Map.of("companyAddress", "Tokyo");
        JsonNode afterPartial = perform(patch(PROJECTS + "/" + projectId).contentType(JSON)
                .content(objectMapper.writeValueAsString(partial)), 200).path("data");
        assertThat(afterPartial.path("companyAddress").asText()).isEqualTo("Tokyo");
        assertThat(afterPartial.path("projectType").asText()).isEqualTo("case_interview");
        assertThat(afterPartial.path("caseTitle").asText()).isEqualTo("Core Rewrite");
        assertThat(afterPartial.path("jobTitle").asText()).isEqualTo("Java Engineer");
    }

    @Test
    void updateProject_rejectsTypeChangeWithoutNewTypeFields() throws Exception {
        long projectId = createCompanyProject("Acme", "Java Engineer").path("project").path("id").asLong();

        Map<String, Object> changeType = Map.of("projectType", "case_interview");
        JsonNode error = perform(patch(PROJECTS + "/" + projectId).contentType(JSON)
                .content(objectMapper.writeValueAsString(changeType)), 400).path("error");

        assertThat(error.path("code").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(detailFields(error)).contains("caseTitle", "caseDescription");
    }

    // ------------------------------------------------------------------
    // API-M1-01 项目列表
    // ------------------------------------------------------------------

    @Test
    void listProjects_supportsKeywordTypeAndPaging() throws Exception {
        createCompanyProject("Acme", "Java Engineer");
        createCaseProject("Beta", "Legacy Migration");

        JsonNode all = perform(get(PROJECTS), 200).path("data");
        assertThat(all.path("total").asLong()).isEqualTo(2);
        assertThat(all.path("page").asInt()).isEqualTo(1);
        assertThat(all.path("pageSize").asInt()).isEqualTo(20);
        assertThat(all.path("totalPages").asInt()).isEqualTo(1);

        JsonNode byType = perform(get(PROJECTS).param("type", "case_interview"), 200).path("data");
        assertThat(byType.path("total").asLong()).isEqualTo(1);
        assertThat(byType.path("items").get(0).path("companyName").asText()).isEqualTo("Beta");

        JsonNode byKeyword = perform(get(PROJECTS).param("keyword", "Java"), 200).path("data");
        assertThat(byKeyword.path("total").asLong()).isEqualTo(1);
        assertThat(byKeyword.path("items").get(0).path("companyName").asText()).isEqualTo("Acme");

        JsonNode noResult = perform(get(PROJECTS).param("keyword", "no-such-project"), 200).path("data");
        assertThat(noResult.path("total").asLong()).isZero();
        assertThat(noResult.path("items").isEmpty()).isTrue();

        JsonNode firstPage = perform(get(PROJECTS)
                .param("page", "1")
                .param("pageSize", "1"), 200).path("data");
        assertThat(firstPage.path("items").size()).isEqualTo(1);
        assertThat(firstPage.path("total").asLong()).isEqualTo(2);
        assertThat(firstPage.path("totalPages").asInt()).isEqualTo(2);
    }

    @Test
    void listProjects_showsNextInterviewDateAndSortsAscending() throws Exception {
        LocalDate today = LocalDate.now();
        long earlyProjectId = createCompanyProject("Early", "Java Engineer")
                .path("project").path("id").asLong();
        createRound(earlyProjectId, "Past", today.minusDays(5).toString(), 60);
        JsonNode next = perform(post(PROJECTS + "/" + earlyProjectId + "/rounds")
                .contentType(JSON).content(objectMapper.writeValueAsString(Map.of(
                        "interviewDate", today.plusDays(10).toString(), "interviewTime", "14:30",
                        "plannedDurationMinutes", 60))), 201).path("data");
        assertThat(next.path("interviewTime").asText()).isEqualTo("14:30");
        createRound(earlyProjectId, "Later", today.plusDays(30).toString(), 60);

        long lateProjectId = createCompanyProject("Late", "Kotlin Engineer")
                .path("project").path("id").asLong();
        createRound(lateProjectId, "Next", today.plusDays(15).toString(), 60);

        long pastProjectId = createCompanyProject("Past", "Go Engineer")
                .path("project").path("id").asLong();
        createRound(pastProjectId, "Past", today.minusDays(10).toString(), 60);

        JsonNode items = perform(get(PROJECTS), 200).path("data").path("items");
        assertThat(items.size()).isEqualTo(3);
        assertThat(items.get(0).path("companyName").asText()).isEqualTo("Early");
        assertThat(items.get(0).path("nextInterviewTime").asText()).isEqualTo("14:30");
        assertThat(items.get(1).path("nextInterviewTime").isNull()).isTrue();
        assertThat(items.get(0).path("nextInterviewDate").asText())
                .isEqualTo(today.plusDays(10).toString());
        assertThat(items.get(1).path("companyName").asText()).isEqualTo("Late");
        assertThat(items.get(1).path("nextInterviewDate").asText())
                .isEqualTo(today.plusDays(15).toString());
        assertThat(items.get(2).path("companyName").asText()).isEqualTo("Past");
        assertThat(items.get(2).path("nextInterviewDate").isNull()).isTrue();
    }

    @Test
    void listProjects_rejectsInvalidPaging() throws Exception {
        perform(get(PROJECTS).param("page", "0"), 400);
        perform(get(PROJECTS).param("pageSize", "101"), 400);
        perform(get(PROJECTS).param("type", "unknown"), 400);
    }

    // ------------------------------------------------------------------
    // API-M1-06 项目概览
    // ------------------------------------------------------------------

    @Test
    void overview_returnsRoundsAndCrossModuleDefaults() throws Exception {
        long projectId = createCompanyProject("Acme", "Java Engineer").path("project").path("id").asLong();
        createRound(projectId, "First", "2026-12-01", 60);
        createRound(projectId, "Second", "2026-12-08", 90);

        JsonNode data = perform(get(PROJECTS + "/" + projectId + "/overview"), 200).path("data");

        assertThat(data.path("project").path("id").asLong()).isEqualTo(projectId);
        assertThat(data.path("project").path("roundCount").asLong()).isEqualTo(2);
        assertThat(data.path("rounds").size()).isEqualTo(2);
        assertThat(data.path("rounds").get(0).path("roundNo").asInt()).isEqualTo(1);
        assertThat(data.path("rounds").get(1).path("roundNo").asInt()).isEqualTo(2);
        assertThat(data.path("rounds").get(0).path("status").asText()).isEqualTo("not_recorded");
        assertThat(data.path("rounds").get(0).path("qaCount").asInt()).isZero();
        assertThat(data.path("rounds").get(0).path("hasReview").asBoolean()).isFalse();

        // 未配置 AI 时，M2 初始化行为 not_generated；M5 无生成记录
        assertThat(data.path("selfIntro").path("draftStatus").asText())
                .isEqualTo("not_generated");
        assertThat(data.path("selfIntro").path("hasFinal").asBoolean()).isFalse();
        assertThat(data.path("selfIntro").path("hasPending").asBoolean()).isFalse();
        assertThat(data.path("selfIntro").path("draftTaskId").isNull()).isTrue();
        assertThat(data.path("aiRecord").path("count").asLong()).isZero();
        assertThat(data.path("aiRecord").path("lastUpdatedAt").isNull()).isTrue();
    }

    // ------------------------------------------------------------------
    // API-M1-08 ~ M1-11 轮次
    // ------------------------------------------------------------------

    @Test
    void listKeepsFullAddressAndUsesEarliestTimeOnSameDay() throws Exception {
        long id = createCompanyProject("Test", "Dev").path("project").path("id").asLong();
        String path = PROJECTS + "/" + id;
        String address = "〒107-0062 東京都港区南青山３－５－１０";
        perform(patch(path).contentType(JSON).content(objectMapper.writeValueAsString(
                Map.of("companyAddress", address, "applicationPlatform", "paiza"))), 200);
        String date = LocalDate.now().plusDays(2).toString();
        createRound(id, "Unscheduled", date, 60);
        for (String time : List.of("15:00", "09:05")) {
            perform(post(path + "/rounds").contentType(JSON).content(objectMapper.writeValueAsString(
                    Map.of("interviewDate", date, "interviewTime", time, "plannedDurationMinutes", 60))), 201);
        }
        JsonNode item = perform(get(PROJECTS), 200).path("data").path("items").get(0);
        assertThat(item.path("companyAddress").asText()).isEqualTo(address);
        assertThat(item.path("applicationPlatform").asText()).isEqualTo("paiza");
        assertThat(item.path("nextInterviewDate").asText()).isEqualTo(date);
        assertThat(item.path("nextInterviewTime").asText()).isEqualTo("09:05");
    }

    @Test
    void interviewLinksAreScopedToEachRound() throws Exception {
        long id = createCompanyProject("Acme", "Dev").path("project").path("id").asLong();
        String path = PROJECTS + "/" + id;
        String link = "https://meet.example.com/abc?key=123&lang=ja";
        JsonNode round = perform(post(path + "/rounds").contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of("interviewDate", "2028-01-12",
                        "plannedDurationMinutes", 60, "interviewUrl", link))), 201).path("data");
        String url = path + "/rounds/" + round.path("id").asLong();
        createRound(id, "Second", "2028-01-13", 60);
        JsonNode rounds = perform(get(path + "/overview"), 200).path("data").path("rounds");
        assertThat(rounds.get(0).path("interviewUrl").asText()).isEqualTo(link);
        assertThat(rounds.get(1).path("interviewUrl").isNull()).isTrue();
        perform(patch(url).contentType(JSON).content("""
                {"interviewUrl":"javascript:alert(1)"}
                """), 400);
        assertThat(perform(patch(url).contentType(JSON).content("""
                {"interviewUrl":null}
                """), 200).path("data").path("interviewUrl").isNull()).isTrue();
    }

    @Test
    void rounds_crudAndLimitAndNumberReuse() throws Exception {
        long projectId = createCompanyProject("Acme", "Java Engineer").path("project").path("id").asLong();

        JsonNode first = createRound(projectId, null, "2026-12-01", 60);
        assertThat(first.path("roundNo").asInt()).isEqualTo(1);
        assertThat(first.path("name").asText()).isEqualTo("第一轮");
        assertThat(first.path("status").asText()).isEqualTo("not_recorded");

        JsonNode second = createRound(projectId, "Second", "2026-12-08", 90);
        assertThat(second.path("roundNo").asInt()).isEqualTo(2);
        createRound(projectId, "Third", "2026-12-15", 120);

        JsonNode limitError = perform(post(PROJECTS + "/" + projectId + "/rounds")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "interviewDate", "2026-12-22",
                        "plannedDurationMinutes", 60))), 409).path("error");
        assertThat(limitError.path("code").asText()).isEqualTo("ROUND_LIMIT_REACHED");

        JsonNode list = perform(get(PROJECTS + "/" + projectId + "/rounds"), 200).path("data");
        assertThat(list.size()).isEqualTo(3);
        assertThat(list.get(0).path("roundNo").asInt()).isEqualTo(1);
        assertThat(list.get(1).path("roundNo").asInt()).isEqualTo(2);
        assertThat(list.get(2).path("roundNo").asInt()).isEqualTo(3);

        long secondRoundId = second.path("id").asLong();
        JsonNode detail = perform(get(PROJECTS + "/" + projectId + "/rounds/" + secondRoundId), 200)
                .path("data");
        assertThat(detail.path("name").asText()).isEqualTo("Second");

        Map<String, Object> roundPatch = new LinkedHashMap<>();
        roundPatch.put("name", "Second Updated");
        roundPatch.put("interviewDate", "2026-12-09");
        roundPatch.put("plannedDurationMinutes", 100);
        JsonNode afterUpdate = perform(patch(PROJECTS + "/" + projectId + "/rounds/" + secondRoundId)
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(roundPatch)), 200).path("data");
        assertThat(afterUpdate.path("name").asText()).isEqualTo("Second Updated");
        assertThat(afterUpdate.path("interviewDate").asText()).isEqualTo("2026-12-09");
        assertThat(afterUpdate.path("plannedDurationMinutes").asInt()).isEqualTo(100);

        String url = PROJECTS + "/" + projectId + "/rounds/" + secondRoundId;
        perform(patch(url).contentType(JSON).content("{\"interviewTime\":\"24:00\"}"), 400);
        assertThat(perform(patch(url).contentType(JSON).content("{\"interviewTime\":\"09:05\"}"), 200)
                .path("data").path("interviewTime").asText()).isEqualTo("09:05");
        assertThat(perform(patch(url).contentType(JSON).content("{\"interviewTime\":null}"), 200)
                .path("data").path("interviewTime").isNull()).isTrue();

        Map<String, Object> invalidDate = Map.of("interviewDate", "2026/12/09");
        JsonNode dateError = perform(patch(PROJECTS + "/" + projectId + "/rounds/" + secondRoundId)
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(invalidDate)), 400).path("error");
        assertThat(dateError.path("code").asText()).isEqualTo("VALIDATION_ERROR");

        JsonNode deleted = perform(delete(PROJECTS + "/" + projectId + "/rounds/" + secondRoundId), 200)
                .path("data");
        assertThat(deleted.path("id").asLong()).isEqualTo(secondRoundId);

        JsonNode afterDelete = perform(get(PROJECTS + "/" + projectId + "/rounds"), 200).path("data");
        assertThat(afterDelete.size()).isEqualTo(2);
        assertThat(roundNumbers(afterDelete)).doesNotContain(2);

        // 删除后重新添加，服务端复用最小空位 roundNo
        JsonNode reAdded = createRound(projectId, "Second Again", "2026-12-10", 80);
        assertThat(reAdded.path("roundNo").asInt()).isEqualTo(2);
    }

    @Test
    void createRound_validatesRequiredFields() throws Exception {
        long projectId = createCompanyProject("Acme", "Java Engineer").path("project").path("id").asLong();

        JsonNode missing = perform(post(PROJECTS + "/" + projectId + "/rounds")
                .contentType(JSON)
                .content("{\"name\":\"First\"}"), 400).path("error");
        assertThat(missing.path("code").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(detailFields(missing)).contains("interviewDate", "plannedDurationMinutes");

        JsonNode invalidDuration = perform(post(PROJECTS + "/" + projectId + "/rounds")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "interviewDate", "2026-12-01",
                        "plannedDurationMinutes", 0))), 400).path("error");
        assertThat(invalidDuration.path("code").asText()).isEqualTo("VALIDATION_ERROR");
    }

    @Test
    void roundOperations_rejectRoundFromAnotherProject() throws Exception {
        long projectOne = createCompanyProject("Acme", "Java Engineer").path("project").path("id").asLong();
        long projectTwo = createCompanyProject("Beta", "Backend Engineer").path("project").path("id").asLong();
        long roundId = createRound(projectOne, "First", "2026-12-01", 60).path("id").asLong();

        JsonNode notFound = perform(get(PROJECTS + "/" + projectTwo + "/rounds/" + roundId), 404)
                .path("error");
        assertThat(notFound.path("code").asText()).isEqualTo("ROUND_NOT_FOUND");

        Map<String, Object> patchBody = Map.of("name", "Hijacked");
        perform(patch(PROJECTS + "/" + projectTwo + "/rounds/" + roundId)
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(patchBody)), 404);
        perform(delete(PROJECTS + "/" + projectTwo + "/rounds/" + roundId), 404);

        JsonNode projectOneRound = perform(
                get(PROJECTS + "/" + projectOne + "/rounds/" + roundId), 200).path("data");
        assertThat(projectOneRound.path("name").asText()).isEqualTo("First");
    }

    // ------------------------------------------------------------------
    // API-M1-05 删除项目
    // ------------------------------------------------------------------

    @Test
    void deleteProject_cascadesRounds() throws Exception {
        long projectId = createCompanyProject("Acme", "Java Engineer").path("project").path("id").asLong();
        createRound(projectId, "First", "2026-12-01", 60);

        JsonNode deleted = perform(delete(PROJECTS + "/" + projectId), 200).path("data");
        assertThat(deleted.path("id").asLong()).isEqualTo(projectId);

        perform(get(PROJECTS + "/" + projectId), 404);
        perform(get(PROJECTS + "/" + projectId + "/rounds"), 404);

        Integer remainingRounds = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM project_round WHERE project_id = ?", Integer.class, projectId);
        assertThat(remainingRounds).isZero();
    }

    // ------------------------------------------------------------------
    // 404 路径
    // ------------------------------------------------------------------

    @Test
    void projectOperations_onMissingProject_returnNotFound() throws Exception {
        JsonNode notFound = perform(get(PROJECTS + "/999999"), 404).path("error");
        assertThat(notFound.path("code").asText()).isEqualTo("PROJECT_NOT_FOUND");

        perform(patch(PROJECTS + "/999999").contentType(JSON).content("{}"), 404);
        perform(delete(PROJECTS + "/999999"), 404);
        perform(get(PROJECTS + "/999999/overview"), 404);
        perform(get(PROJECTS + "/999999/rounds"), 404);
        perform(post(PROJECTS + "/999999/rounds")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "interviewDate", "2026-12-01",
                        "plannedDurationMinutes", 60))), 404);
    }

    // ------------------------------------------------------------------
    // 最近更新时间回写
    // ------------------------------------------------------------------

    @Test
    void roundChanges_touchProjectUpdatedAt() throws Exception {
        long projectId = createCompanyProject("Acme", "Java Engineer").path("project").path("id").asLong();
        Instant before = Instant.parse(perform(get(PROJECTS + "/" + projectId), 200)
                .path("data").path("updatedAt").asText());

        Thread.sleep(50);
        createRound(projectId, "First", "2026-12-01", 60);

        Instant after = Instant.parse(perform(get(PROJECTS + "/" + projectId), 200)
                .path("data").path("updatedAt").asText());
        assertThat(after).isAfter(before);
    }

    // ------------------------------------------------------------------
    // helpers
    // ------------------------------------------------------------------

    private JsonNode createCompanyProject(String companyName, String jobTitle) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("projectType", "company_interview");
        body.put("companyName", companyName);
        body.put("companyNature", "SES");
        body.put("jobTitle", jobTitle);
        body.put("jobDescription", "Java backend development");
        return createProject(body);
    }

    private JsonNode createCaseProject(String companyName, String caseTitle) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("projectType", "case_interview");
        body.put("companyName", companyName);
        body.put("caseTitle", caseTitle);
        body.put("caseDescription", "Legacy migration project");
        return createProject(body);
    }

    private JsonNode createProject(Map<String, Object> body) throws Exception {
        JsonNode response = perform(post(PROJECTS)
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(body)), 201);
        assertThat(response.path("success").asBoolean()).isTrue();
        return response.path("data");
    }

    private JsonNode createRound(long projectId, String name, String interviewDate, int duration)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        if (name != null) {
            body.put("name", name);
        }
        body.put("interviewDate", interviewDate);
        body.put("plannedDurationMinutes", duration);
        return perform(post(PROJECTS + "/" + projectId + "/rounds")
                .contentType(JSON)
                .content(objectMapper.writeValueAsString(body)), 201).path("data");
    }

    private JsonNode perform(MockHttpServletRequestBuilder request, int expectedStatus)
            throws Exception {
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().is(expectedStatus))
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private List<String> detailFields(JsonNode error) {
        List<String> fields = new ArrayList<>();
        error.path("details").forEach(detail -> fields.add(detail.path("field").asText()));
        return fields;
    }

    private List<Integer> roundNumbers(JsonNode rounds) {
        List<Integer> numbers = new ArrayList<>();
        rounds.forEach(round -> numbers.add(round.path("roundNo").asInt()));
        return numbers;
    }
}
