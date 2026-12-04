package com.jobflow.qualification;

import java.nio.charset.StandardCharsets;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class M8QualificationApiIntegrationTest {

    private static final MediaType JSON = MediaType.APPLICATION_JSON;
    private static final String QUALIFICATIONS = "/api/v1/qualifications";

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
        jdbcTemplate.update("DELETE FROM qualification");
    }

    @Test
    void crudRoundTripAndTextScore() throws Exception {
        JsonNode created = create("応用情報技術者", "2026-04-20", "合格");
        long id = created.path("id").asLong();
        assertThat(created.path("name").asText()).isEqualTo("応用情報技術者");
        assertThat(created.path("acquiredDate").asText()).isEqualTo("2026-04-20");
        assertThat(created.path("score").asText()).isEqualTo("合格");

        JsonNode detail = perform(get(QUALIFICATIONS + "/" + id), 200).path("data");
        assertThat(detail.path("id").asLong()).isEqualTo(id);
        assertThat(detail.path("createdAt").asText()).isNotBlank();

        JsonNode updated = perform(put(QUALIFICATIONS + "/" + id).contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "name", "応用情報技術者（更新）",
                        "acquiredDate", "2026-05-01",
                        "score", "920"))), 200).path("data");
        assertThat(updated.path("name").asText()).isEqualTo("応用情報技術者（更新）");
        assertThat(updated.path("acquiredDate").asText()).isEqualTo("2026-05-01");
        assertThat(updated.path("score").asText()).isEqualTo("920");

        JsonNode cleared = perform(put(QUALIFICATIONS + "/" + id).contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "name", "応用情報技術者（更新）",
                        "acquiredDate", "2026-05-01"))), 200).path("data");
        assertThat(cleared.path("score").isNull()).isTrue();

        perform(delete(QUALIFICATIONS + "/" + id), 200);
        perform(get(QUALIFICATIONS + "/" + id), 404);
        JsonNode list = perform(get(QUALIFICATIONS), 200).path("data");
        assertThat(list.path("total").asLong()).isZero();
    }

    @Test
    void listSortsByAcquiredDateDescAndSupportsPagination() throws Exception {
        create("資格 A", "2026-01-01", "1");
        create("資格 B", "2026-03-01", "2");
        create("資格 C", "2026-02-01", "3");

        JsonNode all = perform(get(QUALIFICATIONS), 200).path("data");
        assertThat(all.path("total").asLong()).isEqualTo(3);
        assertThat(all.path("items").get(0).path("name").asText()).isEqualTo("資格 B");
        assertThat(all.path("items").get(1).path("name").asText()).isEqualTo("資格 C");
        assertThat(all.path("items").get(2).path("name").asText()).isEqualTo("資格 A");

        JsonNode firstPage = perform(get(QUALIFICATIONS)
                .param("page", "1")
                .param("pageSize", "2"), 200).path("data");
        assertThat(firstPage.path("items").size()).isEqualTo(2);
        assertThat(firstPage.path("totalPages").asInt()).isEqualTo(2);

        JsonNode secondPage = perform(get(QUALIFICATIONS)
                .param("page", "2")
                .param("pageSize", "2"), 200).path("data");
        assertThat(secondPage.path("items").size()).isEqualTo(1);
        assertThat(secondPage.path("items").get(0).path("name").asText()).isEqualTo("資格 A");

        perform(get(QUALIFICATIONS).param("page", "0"), 400);
        perform(get(QUALIFICATIONS).param("pageSize", "101"), 400);
    }

    @Test
    void allowsDuplicateNames() throws Exception {
        create("TOEIC", "2026-01-01", "800");
        create("TOEIC", "2026-06-01", "850");
        JsonNode list = perform(get(QUALIFICATIONS), 200).path("data");
        assertThat(list.path("total").asLong()).isEqualTo(2);
    }

    @Test
    void validatesFieldsAndReturnsNotFound() throws Exception {
        perform(post(QUALIFICATIONS).contentType(JSON)
                .content("{\"acquiredDate\":\"2026-01-01\"}"), 400);
        perform(post(QUALIFICATIONS).contentType(JSON)
                .content("{\"name\":\"   \",\"acquiredDate\":\"2026-01-01\"}"), 400);
        perform(post(QUALIFICATIONS).contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "name", "a".repeat(101),
                        "acquiredDate", "2026-01-01"))), 400);
        perform(post(QUALIFICATIONS).contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "name", "資格",
                        "acquiredDate", "2026/01/01"))), 400);
        perform(post(QUALIFICATIONS).contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "name", "資格",
                        "acquiredDate", "2026-01-01",
                        "score", "s".repeat(65)))), 400);
        perform(post(QUALIFICATIONS).contentType(JSON)
                .content("{\"name\":\"資格\"}"), 400);

        JsonNode notFound = perform(get(QUALIFICATIONS + "/999999"), 404).path("error");
        assertThat(notFound.path("code").asText()).isEqualTo("QUALIFICATION_NOT_FOUND");

        perform(put(QUALIFICATIONS + "/999999").contentType(JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "name", "資格",
                        "acquiredDate", "2026-01-01"))), 404);
        perform(delete(QUALIFICATIONS + "/999999"), 404);
    }

    private JsonNode create(String name, String acquiredDate, String score) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("acquiredDate", acquiredDate);
        if (score != null) {
            body.put("score", score);
        }
        return perform(post(QUALIFICATIONS).contentType(JSON)
                .content(objectMapper.writeValueAsString(body)), 201).path("data");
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
