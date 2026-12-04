package com.jobflow.questionbank;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class M7QuestionBankApiIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;
    private static final String HEADER = "exam,question_text,option_a,option_b,option_c,option_d,"
            + "answer,section,year,question_no,category,explanation,source_url,external_id";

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
        jdbcTemplate.update("DELETE FROM practice_answer");
        jdbcTemplate.update("DELETE FROM practice_session");
        jdbcTemplate.update("DELETE FROM wrong_item");
        jdbcTemplate.update("DELETE FROM question");
        jdbcTemplate.update("DELETE FROM question_passage");
        jdbcTemplate.update("DELETE FROM ai_config");
    }

    @Test
    void importCsvValidatesDeduplicatesAndReportsRows() throws Exception {
        String csv = String.join("\n",
                HEADER,
                row("応用情報技術者", "AP question 1", "A1", "B1", "C1", "D1", "A", "午前",
                        "2024", "1", "DB", "源解析", "http://src", "ext-1"),
                row("基本情報技術者", "FE question 1", "A2", "B2", "C2", "D2", "B", "午前",
                        "2024", "2", "Network", "", "", "ext-2"),
                row("ap", "AP duplicate", "A1", "B1", "C1", "D1", "A", "", "", "", "", "",
                        "", "ext-1"),
                row("ap", "Invalid answer", "A1", "B1", "C1", "D1", "E", "", "", "", "", "",
                        "", "ext-3"),
                row("TOEIC", "TOEIC Q, with comma\nline2", "A4", "B4", "C4", "D4", "C", "",
                        "", "", "", "source", "", "unknown-csv"),
                row("Unknown exam", "Invalid exam", "A", "B", "C", "D", "A", "", "", "", "",
                        "", "", ""));

        JsonNode result = importCsv(csv, 200).path("data");
        assertThat(result.path("total").asInt()).isEqualTo(6);
        assertThat(result.path("success").asInt()).isEqualTo(3);
        assertThat(result.path("skipped").asInt()).isEqualTo(1);
        assertThat(result.path("failed").asInt()).isEqualTo(2);
        assertThat(result.path("errors").size()).isEqualTo(2);
        assertThat(result.path("errors").get(0).path("rowNumber").asInt()).isEqualTo(5);
        assertThat(result.path("errors").get(0).path("field").asText()).isEqualTo("answer");
        assertThat(result.path("errors").get(1).path("rowNumber").asInt()).isEqualTo(7);
        assertThat(result.path("errors").get(1).path("field").asText()).isEqualTo("exam");

        JsonNode summary = perform(get("/api/v1/question-bank/summary"), 200).path("data");
        assertThat(summary.path("items").size()).isEqualTo(5);
        assertThat(item(summary, "ap").path("questionCount").asInt()).isEqualTo(1);
        assertThat(item(summary, "fe").path("questionCount").asInt()).isEqualTo(1);
        assertThat(item(summary, "toeic").path("questionCount").asInt()).isEqualTo(1);
        assertThat(item(summary, "spi").path("questionCount").asInt()).isZero();
        assertThat(item(summary, "jlpt_n1").path("questionCount").asInt()).isZero();

        JsonNode categories = perform(
                get("/api/v1/question-bank/categories?examCode=ap"), 200).path("data");
        assertThat(categories.path("items").size()).isEqualTo(1);
        assertThat(categories.path("items").get(0).path("category").asText()).isEqualTo("DB");
        assertThat(categories.path("items").get(0).path("questionCount").asInt()).isEqualTo(1);
        assertThat(perform(get("/api/v1/question-bank/categories?examCode=toeic"), 200)
                .path("data").path("items").isEmpty()).isTrue();
        assertThat(perform(get("/api/v1/question-bank/categories?examCode=xx"), 400)
                .path("error").path("code").asText()).isEqualTo("VALIDATION_ERROR");

        JsonNode second = importCsv(csv, 200).path("data");
        assertThat(second.path("total").asInt()).isEqualTo(6);
        assertThat(second.path("success").asInt()).isZero();
        assertThat(second.path("skipped").asInt()).isEqualTo(4);
        assertThat(second.path("failed").asInt()).isEqualTo(2);

        assertThat(count("SELECT count(*) FROM question")).isEqualTo(3);
        Long toeicId = jdbcTemplate.queryForObject(
                "SELECT id FROM question WHERE exam_code = 'toeic' ORDER BY id DESC LIMIT 1",
                Long.class);
        JsonNode toeic = perform(get("/api/v1/questions/" + toeicId), 200).path("data");
        assertThat(toeic.path("questionText").asText()).contains("with comma");
        assertThat(toeic.path("questionText").asText()).contains("\nline2");

        JsonNode missingHeader = importCsv("exam,question_text\nap,Q", 400).path("error");
        assertThat(missingHeader.path("code").asText()).isEqualTo("IMPORT_FILE_INVALID");
        JsonNode wrongExtension = perform(multipart("/api/v1/questions/import")
                .file(new MockMultipartFile("file", "questions.txt", "text/plain",
                        csv.getBytes(StandardCharsets.UTF_8))), 415);
        assertThat(wrongExtension.path("error").path("code").asText())
                .isEqualTo("UNSUPPORTED_FILE_TYPE");
        assertThat(perform(multipart("/api/v1/questions/import"), 400)
                .path("error").path("code").asText()).isEqualTo("IMPORT_FILE_INVALID");
    }

    @Test
    void importHandlesBomAndRejectsInvalidEncodings() throws Exception {
        String csv = HEADER + "\n"
                + row("基本情報技術者", "BOM question", "A", "B", "C", "D", "A", "", "", "",
                        "DB", "", "", "bom-1") + "\n";
        JsonNode result = importCsv("﻿" + csv, 200).path("data");
        assertThat(result.path("success").asInt()).isEqualTo(1);

        JsonNode invalidEncoding = perform(multipart("/api/v1/questions/import")
                .file(new MockMultipartFile("file", "bad.csv", "text/csv",
                        new byte[] { (byte) 0xC3, 0x28 })), 400);
        assertThat(invalidEncoding.path("error").path("code").asText())
                .isEqualTo("IMPORT_FILE_INVALID");
    }

    @Test
    void practiceCheckWrongBookAndAiExplanation() throws Exception {
        importCsv(String.join("\n",
                HEADER,
                row("ap", "AP DB question", "A", "B", "C", "D", "A", "", "", "", "DB",
                        "source explanation", "", "ap-db"),
                row("ap", "AP Algo question", "A", "B", "C", "D", "B", "", "", "", "Algo",
                        "", "", "ap-algo"),
                row("ap", "AP uncategorized", "A", "B", "C", "D", "C", "", "", "", "", "",
                        "", "ap-none"),
                row("fe", "FE question", "A", "B", "C", "D", "D", "", "", "", "Network",
                        "", "", "fe-1"),
                row("toeic", "TOEIC question", "A", "B", "C", "D", "A", "", "", "",
                        "Reading Part 5", "", "", "toeic-1")),
                200);

        assertThat(perform(get("/api/v1/question-bank/summary"), 200)
                .path("data").path("items").get(0).path("questionCount").asInt()).isEqualTo(3);

        JsonNode randomStart = startSession("ap", "random", null, 2);
        long randomSessionId = randomStart.path("sessionId").asLong();
        JsonNode random = randomStart.path("questions");
        assertThat(random.size()).isEqualTo(2);
        assertThat(random.get(0).path("answer").isMissingNode()).isTrue();
        assertThat(random.get(0).path("explanation").isMissingNode()).isTrue();

        JsonNode categories = perform(
                get("/api/v1/question-bank/categories?examCode=ap"), 200).path("data");
        assertThat(categories.path("items").size()).isEqualTo(2);
        assertThat(categories.path("items").get(0).path("category").asText()).isEqualTo("Algo");

        JsonNode categoryStart = startSession("ap", "category", "DB", 10);
        assertThat(categoryStart.path("questions").size()).isEqualTo(1);
        assertThat(categoryStart.path("questions").get(0).path("questionText").asText())
                .isEqualTo("AP DB question");

        assertThat(startSessionResponse("ap", "category", null, 10, 400)
                .path("error").path("code").asText()).isEqualTo("CATEGORY_REQUIRED");
        assertThat(startSessionResponse("xx", "random", null, null, 400)
                .path("error").path("code").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(startSessionResponse("ap", "other", null, null, 400)
                .path("error").path("code").asText()).isEqualTo("VALIDATION_ERROR");
        assertThat(startSessionResponse("ap", "random", null, 0, 400)
                .path("error").path("code").asText()).isEqualTo("VALIDATION_ERROR");

        Long dbQuestionId = jdbcTemplate.queryForObject(
                "SELECT id FROM question WHERE external_id = 'ap-db'", Long.class);
        JsonNode wrong = submitAnswer(randomSessionId, dbQuestionId, "B");
        assertThat(wrong.path("correct").asBoolean()).isFalse();
        assertThat(wrong.path("correctAnswer").asText()).isEqualTo("A");
        assertThat(wrong.path("explanation").asText()).isEqualTo("source explanation");
        long wrongItemId = wrong.path("wrongItemId").asLong();
        assertThat(wrongItemId).isPositive();
        JsonNode summaryAfterWrong = perform(get("/api/v1/question-bank/summary"), 200)
                .path("data");
        assertThat(item(summaryAfterWrong, "ap").path("wrongCount").asInt()).isEqualTo(1);
        assertThat(item(summaryAfterWrong, "fe").path("wrongCount").asInt()).isZero();

        JsonNode wrongAgain = submitAnswer(randomSessionId, dbQuestionId, "c");
        assertThat(wrongAgain.path("wrongItemId").asLong()).isEqualTo(wrongItemId);
        assertThat(count("SELECT count(*) FROM practice_answer WHERE session_id = ?",
                randomSessionId)).isEqualTo(1);

        JsonNode wrongStart = startSession("ap", "wrong", null, 10);
        JsonNode wrongPractice = wrongStart.path("questions");
        assertThat(wrongPractice.size()).isEqualTo(1);
        assertThat(wrongPractice.get(0).path("id").asLong()).isEqualTo(dbQuestionId);

        JsonNode correct = submitAnswer(wrongStart.path("sessionId").asLong(), dbQuestionId, "A");
        assertThat(correct.path("correct").asBoolean()).isTrue();
        assertThat(correct.path("wrongItemId").isNull()).isTrue();
        assertThat(count("SELECT count(*) FROM wrong_item WHERE question_id = ?", dbQuestionId))
                .isEqualTo(1);

        JsonNode detail = perform(get("/api/v1/questions/" + dbQuestionId), 200).path("data");
        assertThat(detail.path("answer").asText()).isEqualTo("A");
        assertThat(detail.path("externalId").isMissingNode()).isTrue();
        assertThat(detail.path("sourceUrl").isMissingNode()).isTrue();

        JsonNode wrongList = perform(get("/api/v1/wrong-items?examCode=ap"), 200).path("data");
        assertThat(wrongList.path("total").asInt()).isEqualTo(1);
        JsonNode wrongRow = wrongList.path("items").get(0);
        assertThat(wrongRow.path("questionId").asLong()).isEqualTo(dbQuestionId);
        assertThat(wrongRow.path("examCode").asText()).isEqualTo("ap");
        assertThat(wrongRow.path("category").asText()).isEqualTo("DB");
        assertThat(wrongRow.path("questionText").asText()).isEqualTo("AP DB question");
        assertThat(perform(get("/api/v1/wrong-items?examCode=fe"), 200)
                .path("data").path("total").asInt()).isZero();
        assertThat(perform(get("/api/v1/wrong-items?examCode=xx"), 400)
                .path("error").path("code").asText()).isEqualTo("VALIDATION_ERROR");

        perform(delete("/api/v1/wrong-items/" + wrongItemId), 200);
        assertThat(count("SELECT count(*) FROM wrong_item")).isZero();
        perform(delete("/api/v1/wrong-items/" + wrongItemId), 404);

        perform(post("/api/v1/practice-sessions/" + randomSessionId + "/answers")
                .contentType(JSON).content(answerJson(dbQuestionId, "E")), 400);
        perform(post("/api/v1/practice-sessions/" + randomSessionId + "/answers")
                .contentType(JSON).content(answerJson(999999, "A")), 404);
        perform(post("/api/v1/practice-sessions/999999/answers")
                .contentType(JSON).content(answerJson(dbQuestionId, "A")), 404);
        perform(get("/api/v1/questions/999999"), 404);

        endSession(randomSessionId);
        perform(post("/api/v1/practice-sessions/" + randomSessionId + "/answers")
                .contentType(JSON).content(answerJson(dbQuestionId, "A")), 409);

        JsonNode noAi = perform(post("/api/v1/questions/" + dbQuestionId + "/ai-explanation"),
                409).path("error");
        assertThat(noAi.path("code").asText()).isEqualTo("AI_NOT_CONFIGURED");

        enableAi();
        aiStub.setContent("AI による解説です。");
        JsonNode generated = perform(
                post("/api/v1/questions/" + dbQuestionId + "/ai-explanation"), 200)
                .path("data");
        assertThat(generated.path("aiExplanation").asText()).isEqualTo("AI による解説です。");
        assertThat(generated.path("explanation").asText()).isEqualTo("source explanation");

        aiStub.setStatus(500);
        perform(post("/api/v1/questions/" + dbQuestionId + "/ai-explanation"), 502);
        JsonNode afterFailure = perform(get("/api/v1/questions/" + dbQuestionId), 200)
                .path("data");
        assertThat(afterFailure.path("aiExplanation").asText()).isEqualTo("AI による解説です。");

        aiStub.setStatus(200);
        aiStub.setContent("更新された AI 解説です。");
        JsonNode regenerated = perform(
                post("/api/v1/questions/" + dbQuestionId + "/ai-explanation"), 200)
                .path("data");
        assertThat(regenerated.path("aiExplanation").asText()).isEqualTo("更新された AI 解説です。");
        assertThat(regenerated.path("explanation").asText()).isEqualTo("source explanation");
        assertThat(count("SELECT count(*) FROM project_ai_record")).isZero();
    }

    @Test
    void imageQuestionsExposeImageUrls() throws Exception {
        String header = HEADER + ",image_urls";
        String imageUrl = "https://example.com/fe/q1.png";
        String imageJson = objectMapper.writeValueAsString(List.of(imageUrl));
        String csv = String.join("\n",
                header,
                row("基本情報技術者", "図を見よ {{fig:0}}", "A1", "B1", "C1", "D1", "A",
                        "基本情報技術者 科目A", "2025r07", "1", "基礎理論", "図の解説",
                        "", "img-1", imageJson),
                row("基本情報技術者", "画像URL不正", "A1", "B1", "C1", "D1", "A",
                        "基本情報技術者 科目A", "2025r07", "2", "基礎理論", "",
                        "", "img-2", "[\"ftp://example.com/a.png\"]"));

        JsonNode result = importCsv(csv, 200).path("data");
        assertThat(result.path("total").asInt()).isEqualTo(2);
        assertThat(result.path("success").asInt()).isEqualTo(1);
        assertThat(result.path("failed").asInt()).isEqualTo(1);
        assertThat(result.path("errors").get(0).path("field").asText())
                .isEqualTo("image_urls");

        Long questionId = jdbcTemplate.queryForObject(
                "SELECT id FROM question WHERE external_id = 'img-1'", Long.class);
        JsonNode detail = perform(get("/api/v1/questions/" + questionId), 200).path("data");
        assertThat(detail.path("questionText").asText()).contains("{{fig:0}}");
        assertThat(detail.path("imageUrls").size()).isEqualTo(1);
        assertThat(detail.path("imageUrls").get(0).asText()).isEqualTo(imageUrl);

        JsonNode imageStart = startSession("fe", "random", null, 10);
        JsonNode practice = imageStart.path("questions");
        assertThat(practice.size()).isEqualTo(1);
        assertThat(practice.get(0).path("imageUrls").get(0).asText()).isEqualTo(imageUrl);

        submitAnswer(imageStart.path("sessionId").asLong(), questionId, "A");

        String updatedImageUrl = "https://example.com/fe/q1-v2.png";
        String updatedImageJson = objectMapper.writeValueAsString(List.of(updatedImageUrl));
        String updatedCsv = String.join("\n",
                header,
                row("基本情報技術者", "図を見よ {{fig:0}}", "A1", "B1", "C1", "D1", "A",
                        "基本情報技術者 科目A", "2025r07", "1", "基礎理論", "図の解説",
                        "", "img-1", updatedImageJson));
        JsonNode updated = importCsv(updatedCsv, 200).path("data");
        assertThat(updated.path("success").asInt()).isZero();
        assertThat(updated.path("skipped").asInt()).isEqualTo(1);

        JsonNode updatedDetail = perform(get("/api/v1/questions/" + questionId), 200)
                .path("data");
        assertThat(updatedDetail.path("imageUrls").get(0).asText())
                .isEqualTo(updatedImageUrl);
    }

    @Test
    void importSupportsSpiJlptAndSharedPassages() throws Exception {
        String header = HEADER + ",passage_key,passage_text,passage_image_urls";
        String material = "次の文章を読み、問いに答えよ。";
        String imageUrl = "https://example.com/jlpt/p1.png";
        String imageJson = objectMapper.writeValueAsString(List.of(imageUrl));
        String csv = String.join("\n",
                header,
                row("JLPT N1", "JLPT passage Q1", "A1", "B1", "C1", "D1", "A", "読解",
                        "2025", "1", "読解", "", "", "jlpt-1", "p1", material, imageJson),
                row("jlpt_n1", "JLPT passage Q2", "A2", "B2", "C2", "D2", "B", "読解",
                        "2025", "2", "読解", "", "", "jlpt-2", "p1", material, imageJson),
                row("jlpt_n1", "JLPT standalone", "A3", "B3", "C3", "D3", "C", "",
                        "", "", "", "", "", "jlpt-3", "", "", ""),
                row("SPI", "SPI standalone", "A4", "B4", "C4", "D4", "D", "言語",
                        "", "", "言語", "", "", "spi-1", "", "", ""),
                row("jlpt_n1", "bad material 1", "A", "B", "C", "D", "A", "", "", "",
                        "", "", "", "bad-1", "p2", "材料A", ""),
                row("jlpt_n1", "bad material 2", "A", "B", "C", "D", "A", "", "", "",
                        "", "", "", "bad-2", "p2", "材料B", ""),
                row("spi", "material without key", "A", "B", "C", "D", "A", "", "", "",
                        "", "", "", "bad-3", "", "孤立材料", ""),
                row("spi", "key without material", "A", "B", "C", "D", "A", "", "", "",
                        "", "", "", "bad-4", "p3", "", ""));

        JsonNode result = importCsv(csv, 200).path("data");
        assertThat(result.path("total").asInt()).isEqualTo(8);
        assertThat(result.path("success").asInt()).isEqualTo(4);
        assertThat(result.path("skipped").asInt()).isZero();
        assertThat(result.path("failed").asInt()).isEqualTo(4);
        assertThat(result.path("errors").size()).isEqualTo(3);

        JsonNode summary = perform(get("/api/v1/question-bank/summary"), 200).path("data");
        assertThat(item(summary, "jlpt_n1").path("questionCount").asInt()).isEqualTo(3);
        assertThat(item(summary, "spi").path("questionCount").asInt()).isEqualTo(1);

        JsonNode practiceStart = startSession("jlpt_n1", "random", null, 10);
        JsonNode practice = practiceStart.path("questions");
        assertThat(practice.size()).isEqualTo(3);
        int firstGroupIndex = indexOfPractice(practice, "JLPT passage Q1");
        int secondGroupIndex = indexOfPractice(practice, "JLPT passage Q2");
        assertThat(Math.abs(firstGroupIndex - secondGroupIndex)).isEqualTo(1);
        JsonNode passage = practice.get(firstGroupIndex).path("passage");
        assertThat(passage.path("text").asText()).isEqualTo(material);
        assertThat(passage.path("imageUrls").get(0).asText()).isEqualTo(imageUrl);
        assertThat(practice.get(indexOfPractice(practice, "JLPT standalone"))
                .path("passage").isNull()).isTrue();

        Long jlptQuestionId = jdbcTemplate.queryForObject(
                "SELECT id FROM question WHERE external_id = 'jlpt-1'", Long.class);
        JsonNode detail = perform(get("/api/v1/questions/" + jlptQuestionId), 200)
                .path("data");
        assertThat(detail.path("passage").path("text").asText()).isEqualTo(material);

        String updatedMaterial = "更新された共通材料";
        String updatedCsv = String.join("\n",
                header,
                row("JLPT N1", "JLPT passage Q1", "A1", "B1", "C1", "D1", "A", "読解",
                        "2025", "1", "読解", "", "", "jlpt-1", "p1", updatedMaterial,
                        imageJson),
                row("jlpt_n1", "JLPT passage Q2", "A2", "B2", "C2", "D2", "B", "読解",
                        "2025", "2", "読解", "", "", "jlpt-2", "p1", updatedMaterial,
                        imageJson));
        JsonNode updated = importCsv(updatedCsv, 200).path("data");
        assertThat(updated.path("success").asInt()).isZero();
        assertThat(updated.path("skipped").asInt()).isEqualTo(2);
        assertThat(perform(get("/api/v1/questions/" + jlptQuestionId), 200)
                .path("data").path("passage").path("text").asText())
                .isEqualTo(updatedMaterial);

        enableAi();
        aiStub.setContent("AI 解説です。");
        JsonNode generated = perform(
                post("/api/v1/questions/" + jlptQuestionId + "/ai-explanation"), 200)
                .path("data");
        assertThat(generated.path("aiExplanation").asText()).isEqualTo("AI 解説です。");
        assertThat(aiStub.lastRequestBody()).contains(updatedMaterial);
    }

    @Test
    void reimportLinksExistingQuestionsToPassage() throws Exception {
        importCsv(String.join("\n",
                HEADER,
                row("jlpt_n1", "Link Q1", "A", "B", "C", "D", "A", "", "", "", "読解",
                        "", "", "link-1"),
                row("jlpt_n1", "Link Q2", "A", "B", "C", "D", "B", "", "", "", "読解",
                        "", "", "link-2")), 200);
        Long questionId = jdbcTemplate.queryForObject(
                "SELECT id FROM question WHERE external_id = 'link-1'", Long.class);
        assertThat(perform(get("/api/v1/questions/" + questionId), 200)
                .path("data").path("passage").isNull()).isTrue();

        String passageHeader = HEADER + ",passage_key,passage_text";
        JsonNode linked = importCsv(String.join("\n",
                passageHeader,
                row("jlpt_n1", "Link Q1", "A", "B", "C", "D", "A", "", "", "", "読解",
                        "", "", "link-1", "p-link", "共通材料"),
                row("jlpt_n1", "Link Q2", "A", "B", "C", "D", "B", "", "", "", "読解",
                        "", "", "link-2", "p-link", "共通材料")), 200).path("data");
        assertThat(linked.path("success").asInt()).isZero();
        assertThat(linked.path("skipped").asInt()).isEqualTo(2);
        assertThat(linked.path("failed").asInt()).isZero();

        JsonNode detail = perform(get("/api/v1/questions/" + questionId), 200).path("data");
        assertThat(detail.path("passage").path("text").asText()).isEqualTo("共通材料");
        assertThat(count("SELECT count(*) FROM question")).isEqualTo(2);
    }

    @Test
    void questionsSupportMoreThanFourOptions() throws Exception {
        String header = HEADER + ",option_e,option_f";
        String csv = String.join("\n",
                header,
                row("基本情報技術者", "6 択の問題", "A1", "B1", "C1", "D1", "F",
                        "基本情報技術者 科目B", "2026r08", "1", "アルゴリズム",
                        "6 択の解説", "", "opt-6", "E1", "F1"));

        assertThat(importCsv(csv, 200).path("data").path("success").asInt())
                .isEqualTo(1);
        Long questionId = jdbcTemplate.queryForObject(
                "SELECT id FROM question WHERE external_id = 'opt-6'", Long.class);

        JsonNode detail = perform(get("/api/v1/questions/" + questionId), 200).path("data");
        assertThat(detail.path("answer").asText()).isEqualTo("F");
        assertThat(detail.path("options").size()).isEqualTo(6);
        assertThat(detail.path("options").get(5).asText()).isEqualTo("F1");

        JsonNode optionStart = startSession("fe", "random", null, 10);
        JsonNode practice = optionStart.path("questions");
        assertThat(practice.get(0).path("options").size()).isEqualTo(6);
        long optionSessionId = optionStart.path("sessionId").asLong();

        JsonNode correct = submitAnswer(optionSessionId, questionId, "f");
        assertThat(correct.path("correct").asBoolean()).isTrue();
        assertThat(correct.path("correctAnswer").asText()).isEqualTo("F");

        perform(post("/api/v1/practice-sessions/" + optionSessionId + "/answers")
                .contentType(JSON).content(answerJson(questionId, "G")), 400);
    }

    @Test
    void practiceSessionsPrioritizeUnseenQuestions() throws Exception {
        importCsv(String.join("\n",
                HEADER,
                row("ap", "Unseen 1", "A", "B", "C", "D", "A", "", "", "", "DB", "", "", "u1"),
                row("ap", "Unseen 2", "A", "B", "C", "D", "B", "", "", "", "DB", "", "", "u2"),
                row("ap", "Unseen 3", "A", "B", "C", "D", "C", "", "", "", "Algo", "", "", "u3"),
                row("ap", "Unseen 4", "A", "B", "C", "D", "D", "", "", "", "", "", "", "u4")),
                200);

        Set<Long> allIds = new HashSet<>(jdbcTemplate.queryForList(
                "SELECT id FROM question WHERE exam_code = 'ap'", Long.class));
        JsonNode first = startSession("ap", "random", null, 2);
        long firstSessionId = first.path("sessionId").asLong();
        Set<Long> firstIds = questionIds(first.path("questions"));
        assertThat(firstIds).hasSize(2);
        for (Long questionId : firstIds) {
            submitAnswer(firstSessionId, questionId, "A");
        }

        JsonNode second = startSession("ap", "random", null, 2);
        Set<Long> secondIds = questionIds(second.path("questions"));
        Set<Long> expectedUnseen = new HashSet<>(allIds);
        expectedUnseen.removeAll(firstIds);
        assertThat(secondIds).isEqualTo(expectedUnseen);

        Long answeredSecond = secondIds.iterator().next();
        submitAnswer(second.path("sessionId").asLong(), answeredSecond, "A");
        Set<Long> remainingUnseen = new HashSet<>(expectedUnseen);
        remainingUnseen.remove(answeredSecond);

        JsonNode third = startSession("ap", "random", null, 4);
        assertThat(third.path("questions").size()).isEqualTo(4);
        long firstIdOfThird = third.path("questions").get(0).path("id").asLong();
        assertThat(remainingUnseen).contains(firstIdOfThird);

        endSession(firstSessionId);
        endSession(second.path("sessionId").asLong());
        endSession(third.path("sessionId").asLong());
    }

    @Test
    void practiceHistoryDetailAndStats() throws Exception {
        importCsv(String.join("\n",
                HEADER,
                row("ap", "History DB 1", "A", "B", "C", "D", "A", "", "", "", "DB",
                        "", "", "h1"),
                row("ap", "History DB 2", "A", "B", "C", "D", "B", "", "", "", "DB",
                        "", "", "h2"),
                row("ap", "History Algo", "A", "B", "C", "D", "C", "", "", "", "Algo",
                        "", "", "h3"),
                row("ap", "History Uncategorized", "A", "B", "C", "D", "D", "", "", "",
                        "", "", "", "h4")),
                200);

        long h4 = questionIdByExternalId("h4");
        Map<Long, String> correctAnswers = new LinkedHashMap<>();
        for (String externalId : List.of("h1", "h2", "h3", "h4")) {
            long questionId = questionIdByExternalId(externalId);
            correctAnswers.put(questionId, correctAnswer(questionId));
        }

        JsonNode dbStart = startSession("ap", "category", "DB", 10);
        long dbSessionId = dbStart.path("sessionId").asLong();
        List<Long> dbQuestionIds = new ArrayList<>(questionIds(dbStart.path("questions")));
        assertThat(dbQuestionIds).hasSize(2);
        submitAnswer(dbSessionId, dbQuestionIds.get(0),
                correctAnswers.get(dbQuestionIds.get(0)));
        submitAnswer(dbSessionId, dbQuestionIds.get(1),
                wrongAnswer(correctAnswers.get(dbQuestionIds.get(1))));
        JsonNode dbEnd = endSession(dbSessionId);
        assertThat(dbEnd.path("status").asText()).isEqualTo("completed");
        assertThat(dbEnd.path("answeredCount").asInt()).isEqualTo(2);
        assertThat(dbEnd.path("correctCount").asInt()).isEqualTo(1);

        JsonNode algoStart = startSession("ap", "category", "Algo", 10);
        long algoSessionId = algoStart.path("sessionId").asLong();
        long algoQuestionId = algoStart.path("questions").get(0).path("id").asLong();
        submitAnswer(algoSessionId, algoQuestionId, correctAnswers.get(algoQuestionId));

        JsonNode randomStart = startSession("ap", "random", null, 1);
        long randomSessionId = randomStart.path("sessionId").asLong();
        long randomQuestionId = randomStart.path("questions").get(0).path("id").asLong();
        assertThat(randomQuestionId).isEqualTo(h4);
        submitAnswer(randomSessionId, randomQuestionId, correctAnswers.get(randomQuestionId));

        long wrongQuestionId = dbQuestionIds.get(1);
        JsonNode wrongStart = startSession("ap", "wrong", null, 10);
        long wrongSessionId = wrongStart.path("sessionId").asLong();
        assertThat(wrongStart.path("questions").size()).isEqualTo(1);
        assertThat(wrongStart.path("questions").get(0).path("id").asLong())
                .isEqualTo(wrongQuestionId);
        submitAnswer(wrongSessionId, wrongQuestionId, correctAnswers.get(wrongQuestionId));
        endSession(wrongSessionId);

        JsonNode emptyStart = startSession("ap", "category", "Nope", 10);
        assertThat(emptyStart.path("sessionId").isNull()).isTrue();
        assertThat(emptyStart.path("questions").isEmpty()).isTrue();

        JsonNode history = perform(
                get("/api/v1/practice-sessions?examCode=ap&page=1&pageSize=10"), 200)
                .path("data");
        assertThat(history.path("total").asInt()).isEqualTo(4);
        JsonNode dbItem = sessionItem(history, dbSessionId);
        assertThat(dbItem.path("status").asText()).isEqualTo("completed");
        assertThat(dbItem.path("answeredCount").asInt()).isEqualTo(2);
        assertThat(dbItem.path("correctCount").asInt()).isEqualTo(1);
        JsonNode algoItem = sessionItem(history, algoSessionId);
        assertThat(algoItem.path("status").asText()).isEqualTo("in_progress");
        assertThat(algoItem.path("answeredCount").asInt()).isEqualTo(1);
        JsonNode randomItem = sessionItem(history, randomSessionId);
        assertThat(randomItem.path("status").asText()).isEqualTo("in_progress");
        assertThat(sessionItem(history, wrongSessionId).path("status").asText())
                .isEqualTo("completed");

        JsonNode detail = perform(get("/api/v1/practice-sessions/" + dbSessionId), 200)
                .path("data");
        assertThat(detail.path("answers").size()).isEqualTo(2);
        boolean sawIncorrect = false;
        for (JsonNode answer : detail.path("answers")) {
            assertThat(answer.path("selectedOptionText").asText()).isNotBlank();
            assertThat(answer.path("correctOptionText").asText()).isNotBlank();
            if (!answer.path("correct").asBoolean()) {
                sawIncorrect = true;
            }
        }
        assertThat(sawIncorrect).isTrue();

        endSession(algoSessionId);
        endSession(randomSessionId);
        perform(post("/api/v1/practice-sessions/" + dbSessionId + "/answers")
                .contentType(JSON).content(answerJson(wrongQuestionId,
                        correctAnswers.get(wrongQuestionId))), 409);

        JsonNode stats = perform(get("/api/v1/question-bank/stats"), 200).path("data");
        JsonNode apStat = examStat(stats, "ap");
        assertThat(apStat.path("totalQuestions").asInt()).isEqualTo(4);
        assertThat(apStat.path("practicedQuestions").asInt()).isEqualTo(4);
        assertThat(apStat.path("unseenQuestions").asInt()).isZero();
        assertThat(apStat.path("totalAnswers").asInt()).isEqualTo(5);
        assertThat(apStat.path("correctAnswers").asInt()).isEqualTo(4);
        assertThat(apStat.path("coverageRate").asDouble()).isCloseTo(1.0, within(0.0001));
        assertThat(apStat.path("accuracyRate").asDouble()).isCloseTo(0.8, within(0.0001));

        JsonNode dbCategory = categoryStat(stats, "ap", "DB");
        assertThat(dbCategory.path("totalQuestions").asInt()).isEqualTo(2);
        assertThat(dbCategory.path("practicedQuestions").asInt()).isEqualTo(2);
        assertThat(dbCategory.path("totalAnswers").asInt()).isEqualTo(3);
        assertThat(dbCategory.path("correctAnswers").asInt()).isEqualTo(2);

        JsonNode algoCategory = categoryStat(stats, "ap", "Algo");
        assertThat(algoCategory.path("totalQuestions").asInt()).isEqualTo(1);
        assertThat(algoCategory.path("practicedQuestions").asInt()).isEqualTo(1);
        assertThat(algoCategory.path("totalAnswers").asInt()).isEqualTo(1);
        assertThat(algoCategory.path("correctAnswers").asInt()).isEqualTo(1);

        JsonNode uncategorized = categoryStat(stats, "ap", null);
        assertThat(uncategorized.path("totalQuestions").asInt()).isEqualTo(1);
        assertThat(uncategorized.path("practicedQuestions").asInt()).isEqualTo(1);
        assertThat(uncategorized.path("totalAnswers").asInt()).isEqualTo(1);
        assertThat(uncategorized.path("correctAnswers").asInt()).isEqualTo(1);
    }

    @Test
    void wrongItemListIsPaginatedAndSorted() throws Exception {
        importCsv(HEADER + "\n"
                + row("ap", "Q1", "A", "B", "C", "D", "A", "", "", "", "DB", "", "", "q1")
                + "\n"
                + row("ap", "Q2", "A", "B", "C", "D", "A", "", "", "", "DB", "", "", "q2")
                + "\n"
                + row("ap", "Q3", "A", "B", "C", "D", "A", "", "", "", "DB", "", "", "q3")
                + "\n", 200);
        Long q1 = jdbcTemplate.queryForObject(
                "SELECT id FROM question WHERE external_id = 'q1'", Long.class);
        Long q2 = jdbcTemplate.queryForObject(
                "SELECT id FROM question WHERE external_id = 'q2'", Long.class);
        Long q3 = jdbcTemplate.queryForObject(
                "SELECT id FROM question WHERE external_id = 'q3'", Long.class);
        long sessionId = startSession("ap", "random", null, 10).path("sessionId").asLong();
        checkWrong(sessionId, q1);
        Thread.sleep(10);
        checkWrong(sessionId, q2);
        Thread.sleep(10);
        checkWrong(sessionId, q3);

        JsonNode firstPage = perform(get("/api/v1/wrong-items?page=1&pageSize=2"), 200)
                .path("data");
        assertThat(firstPage.path("total").asInt()).isEqualTo(3);
        assertThat(firstPage.path("items").size()).isEqualTo(2);
        assertThat(firstPage.path("items").get(0).path("questionId").asLong()).isEqualTo(q3);
        assertThat(firstPage.path("items").get(1).path("questionId").asLong()).isEqualTo(q2);

        JsonNode secondPage = perform(get("/api/v1/wrong-items?page=2&pageSize=2"), 200)
                .path("data");
        assertThat(secondPage.path("items").size()).isEqualTo(1);
        assertThat(secondPage.path("items").get(0).path("questionId").asLong()).isEqualTo(q1);
    }

    private JsonNode startSession(String examCode, String mode, String category, Integer limit)
            throws Exception {
        return startSessionResponse(examCode, mode, category, limit, 200).path("data");
    }

    private JsonNode startSessionResponse(String examCode, String mode, String category,
            Integer limit, int expectedStatus) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("examCode", examCode);
        body.put("mode", mode);
        if (category != null) {
            body.put("category", category);
        }
        if (limit != null) {
            body.put("limit", limit);
        }
        return perform(post("/api/v1/practice-sessions").contentType(JSON)
                .content(objectMapper.writeValueAsString(body)), expectedStatus);
    }

    private JsonNode submitAnswer(long sessionId, long questionId, String selectedAnswer)
            throws Exception {
        return perform(post("/api/v1/practice-sessions/" + sessionId + "/answers")
                .contentType(JSON).content(answerJson(questionId, selectedAnswer)), 200)
                .path("data");
    }

    private String answerJson(long questionId, String selectedAnswer) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("questionId", questionId);
        body.put("selectedAnswer", selectedAnswer);
        return objectMapper.writeValueAsString(body);
    }

    private JsonNode endSession(long sessionId) throws Exception {
        return perform(post("/api/v1/practice-sessions/" + sessionId + "/end"), 200)
                .path("data");
    }

    private Set<Long> questionIds(JsonNode questions) {
        Set<Long> ids = new HashSet<>();
        for (JsonNode question : questions) {
            ids.add(question.path("id").asLong());
        }
        return ids;
    }

    private long questionIdByExternalId(String externalId) {
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM question WHERE external_id = ?", Long.class, externalId);
        if (id == null) {
            throw new AssertionError("Missing question: " + externalId);
        }
        return id;
    }

    private String correctAnswer(long questionId) {
        String answer = jdbcTemplate.queryForObject(
                "SELECT answer FROM question WHERE id = ?", String.class, questionId);
        if (answer == null) {
            throw new AssertionError("Missing question answer: " + questionId);
        }
        return answer;
    }

    private String wrongAnswer(String correctAnswer) {
        return "A".equals(correctAnswer) ? "B" : "A";
    }

    private JsonNode sessionItem(JsonNode history, long sessionId) {
        for (JsonNode item : history.path("items")) {
            if (item.path("id").asLong() == sessionId) {
                return item;
            }
        }
        throw new AssertionError("Missing session: " + sessionId);
    }

    private JsonNode examStat(JsonNode stats, String examCode) {
        for (JsonNode item : stats.path("exams")) {
            if (examCode.equals(item.path("examCode").asText())) {
                return item;
            }
        }
        throw new AssertionError("Missing exam stat: " + examCode);
    }

    private JsonNode categoryStat(JsonNode stats, String examCode, String category) {
        for (JsonNode item : stats.path("categories")) {
            if (!examCode.equals(item.path("examCode").asText())) {
                continue;
            }
            boolean matches = category == null
                    ? item.path("category").isNull()
                    : category.equals(item.path("category").asText());
            if (matches) {
                return item;
            }
        }
        throw new AssertionError("Missing category stat: " + examCode + "/" + category);
    }

    private String row(String... values) {
        return Arrays.stream(values)
                .map(this::csvValue)
                .collect(Collectors.joining(","));
    }

    private String csvValue(String value) {
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private void checkWrong(long sessionId, long questionId) throws Exception {
        submitAnswer(sessionId, questionId, "D");
    }

    private JsonNode item(JsonNode summary, String examCode) {
        for (JsonNode item : summary.path("items")) {
            if (examCode.equals(item.path("examCode").asText())) {
                return item;
            }
        }
        throw new AssertionError("Missing exam item: " + examCode);
    }

    private int indexOfPractice(JsonNode practice, String questionText) {
        for (int index = 0; index < practice.size(); index++) {
            if (questionText.equals(practice.get(index).path("questionText").asText())) {
                return index;
            }
        }
        throw new AssertionError("Missing practice question: " + questionText);
    }

    private JsonNode importCsv(String content, int expectedStatus) throws Exception {
        return perform(multipart("/api/v1/questions/import")
                .file(new MockMultipartFile("file", "questions.csv", "text/csv",
                        content.getBytes(StandardCharsets.UTF_8))), expectedStatus);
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
