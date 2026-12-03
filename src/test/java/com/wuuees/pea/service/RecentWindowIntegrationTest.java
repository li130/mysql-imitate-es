package com.wuuees.pea.service;

import com.wuuees.pea.domain.GlobalStats;
import com.wuuees.pea.dto.ArticleSearchResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:recent-window-test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/h2/schema.sql",
        "app.search.recent-days=30",
        "logging.level.com.wuuees.pea.mapper=warn"
})
class RecentWindowIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private GlobalStatsService globalStatsService;

    @Autowired
    private ArticleSearchService articleSearchService;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.update("DELETE FROM article_inverted_index");
        jdbcTemplate.update("DELETE FROM article_stats");
        jdbcTemplate.update("DELETE FROM global_stats");
        jdbcTemplate.update("DELETE FROM articles");
        globalStatsService.markDirty();
    }

    @Test
    void shouldIgnoreArticlesOutsideRecentWindow() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime oldTime = now.minusDays(40);

        insertArticle("old", "Legacy", "legacy article", oldTime);
        insertArticle("new", "Current", "current article", now);

        insertStats("old", 5, 20);
        insertStats("new", 2, 3);
        insertPosting("old", "legacy", (byte) 2, 1);
        insertPosting("new", "current", (byte) 2, 1);

        globalStatsService.rebuild();

        List<GlobalStats> stats = globalStatsService.listStats();
        assertThat(stats).hasSize(2);
        assertThat(stats.get(0).getTotalDocs()).isEqualTo(1L);
        assertThat(stats.get(1).getTotalDocs()).isEqualTo(1L);
        assertThat(stats.get(1).getSumDocLen()).isEqualTo(3L);

        ArticleSearchResponse oldResult = articleSearchService.search("legacy", "OR", 0, 20);
        assertThat(oldResult.total()).isZero();

        ArticleSearchResponse newResult = articleSearchService.search("current", "OR", 0, 20);
        assertThat(newResult.total()).isEqualTo(1L);
        assertThat(newResult.items()).hasSize(1);
    }

    private void insertArticle(String id, String title, String content, LocalDateTime createdAt) {
        jdbcTemplate.update(
                "INSERT INTO articles(id, title, content, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
                id, title, content, createdAt, createdAt
        );
    }

    private void insertStats(String articleId, int titleLength, int contentLength) {
        jdbcTemplate.update(
                "INSERT INTO article_stats(article_id, field, doc_length) VALUES (?, ?, ?)",
                articleId, (byte) 1, titleLength
        );
        jdbcTemplate.update(
                "INSERT INTO article_stats(article_id, field, doc_length) VALUES (?, ?, ?)",
                articleId, (byte) 2, contentLength
        );
    }

    private void insertPosting(String articleId, String term, byte field, int termFreq) {
        jdbcTemplate.update(
                "INSERT INTO article_inverted_index(id, term, article_id, field, term_freq) VALUES (?, ?, ?, ?, ?)",
                articleId + "-" + term, term, articleId, field, termFreq
        );
    }
}
