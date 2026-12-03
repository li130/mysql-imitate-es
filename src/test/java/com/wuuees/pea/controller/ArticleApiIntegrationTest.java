package com.wuuees.pea.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wuuees.pea.dto.ArticleReq;
import com.wuuees.pea.service.GlobalStatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:article-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/h2/schema.sql",
        "app.search.recent-days=0",
        "logging.level.com.wuuees.pea.mapper=warn"
})
@AutoConfigureMockMvc
class ArticleApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private GlobalStatsService globalStatsService;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.update("DELETE FROM article_inverted_index");
        jdbcTemplate.update("DELETE FROM article_stats");
        jdbcTemplate.update("DELETE FROM global_stats");
        jdbcTemplate.update("DELETE FROM articles");
        globalStatsService.markDirty();
    }

    @Test
    void shouldCreateAndSearchArticle() throws Exception {
        String id = createArticle("Spring Boot Guide", "Spring is a Java framework");

        mockMvc.perform(get("/api/articles/search")
                        .param("q", "Spring Boot")
                        .param("mode", "AND"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(id))
                .andExpect(jsonPath("$.items[0].score").isNumber());

        mockMvc.perform(get("/api/admin/search/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].totalDocs").value(1))
                .andExpect(jsonPath("$[1].totalDocs").value(1));
    }

    @Test
    void shouldSupportOrAndModes() throws Exception {
        String springId = createArticle("Spring Guide", "Spring framework");
        String bootId = createArticle("Boot Guide", "Boot application");

        mockMvc.perform(get("/api/articles/search")
                        .param("q", "Spring Boot")
                        .param("mode", "AND"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(get("/api/articles/search")
                        .param("q", "Spring Boot")
                        .param("mode", "OR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].id").exists());

        mockMvc.perform(get("/api/articles/search")
                        .param("q", "Spring")
                        .param("mode", "OR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(springId));

        mockMvc.perform(get("/api/articles/search")
                        .param("q", "Boot")
                        .param("mode", "OR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].id").value(bootId));
    }

    @Test
    void shouldRebuildIndexWhenArticleUpdated() throws Exception {
        String id = createArticle("Java Basics", "Java collections");

        mockMvc.perform(put("/api/articles/{id}", id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new ArticleReq("Python Basics", "Python crawler"))))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/articles/search").param("q", "Java"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(get("/api/articles/search").param("q", "Python"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(id));
    }

    @Test
    void shouldRemoveIndexWhenArticleDeleted() throws Exception {
        String id = createArticle("Delete Me", "temporary content");

        mockMvc.perform(delete("/api/articles/{id}", id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/articles/search").param("q", "temporary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(get("/api/articles/{id}", id))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRejectInvalidSearchMode() throws Exception {
        mockMvc.perform(get("/api/articles/search")
                        .param("q", "spring")
                        .param("mode", "XOR"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldPopulatePositionsAndBackfillThroughReindex() throws Exception {
        String id = createArticle("Position Test", "echo echo spring");

        String positions = jdbcTemplate.queryForObject(
                "SELECT positions FROM article_inverted_index WHERE article_id = ? AND field = 2 AND term = 'echo'",
                String.class, id);
        JsonNode positionArray = objectMapper.readTree(positions);
        org.junit.jupiter.api.Assertions.assertEquals(2, positionArray.size());
        org.junit.jupiter.api.Assertions.assertEquals(0, positionArray.get(0).asInt());
        org.junit.jupiter.api.Assertions.assertEquals(1, positionArray.get(1).asInt());

        jdbcTemplate.update("UPDATE article_inverted_index SET positions = NULL WHERE article_id = ?", id);
        mockMvc.perform(post("/api/admin/search/reindex").param("batchSize", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reindexed").value(1));

        positions = jdbcTemplate.queryForObject(
                "SELECT positions FROM article_inverted_index WHERE article_id = ? AND field = 2 AND term = 'echo'",
                String.class, id);
        org.junit.jupiter.api.Assertions.assertEquals(2, objectMapper.readTree(positions).size());
    }

    @Test
    void shouldTraverseSearchAfterWithoutDuplicates() throws Exception {
        Set<String> expected = new HashSet<>();
        for (int index = 0; index < 5; index++) {
            expected.add(createArticle("Cursor Article " + index, "pagination cursor sorting"));
        }

        List<String> actual = new ArrayList<>();
        String cursor = null;
        int pages = 0;
        do {
            var request = get("/api/articles/search")
                    .param("q", "pagination")
                    .param("size", "2");
            if (cursor != null) {
                request.param("searchAfter", cursor);
            }
            String response = mockMvc.perform(request)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.total").value(5))
                    .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
            JsonNode page = objectMapper.readTree(response);
            page.get("items").forEach(item -> actual.add(item.get("id").asText()));
            cursor = page.hasNonNull("nextSearchAfter") ? page.get("nextSearchAfter").asText() : null;
            pages++;
        } while (cursor != null && pages < 10);

        org.junit.jupiter.api.Assertions.assertEquals(5, actual.size());
        org.junit.jupiter.api.Assertions.assertEquals(expected, new HashSet<>(actual));
    }

    @Test
    void shouldSupportFuzzyAndSynonymExpansion() throws Exception {
        String springId = createArticle("Spring Boot Guide", "spring framework");
        createArticle("JVM Internals", "java virtual machine internals");
        String jvmBootId = createArticle("JVM Boot Guide", "jvm boot tuning");

        mockMvc.perform(get("/api/articles/search").param("q", "sprng").param("fuzzy", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0));

        mockMvc.perform(get("/api/articles/search").param("q", "sprng").param("fuzzy", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(springId));

        mockMvc.perform(get("/api/articles/search").param("q", "虚拟机").param("fuzzy", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2));

        mockMvc.perform(get("/api/articles/search")
                        .param("q", "虚拟机 boot")
                        .param("mode", "AND")
                        .param("fuzzy", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].id").value(jvmBootId));
    }

    @Test
    void shouldRejectInvalidSearchAfterCursor() throws Exception {
        mockMvc.perform(get("/api/articles/search")
                        .param("q", "spring")
                        .param("searchAfter", "not-a-valid-cursor"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldServeSearchWorkspaceAndFrontendAssets() throws Exception {
        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Luma Search")));

        mockMvc.perform(get("/app.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("createSearchController")));
    }

    private String createArticle(String title, String content) throws Exception {
        String body = objectMapper.writeValueAsString(new ArticleReq(title, content));
        String response = mockMvc.perform(post("/api/articles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        JsonNode node = objectMapper.readTree(response);
        return node.get("id").asText();
    }
}
