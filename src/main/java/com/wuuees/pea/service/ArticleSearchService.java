package com.wuuees.pea.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wuuees.pea.config.SearchProperties;
import com.wuuees.pea.dto.ArticleSearchHit;
import com.wuuees.pea.dto.ArticleSearchQuery;
import com.wuuees.pea.dto.ArticleSearchResponse;
import com.wuuees.pea.mapper.ArticleSearchMapper;
import com.wuuees.pea.service.QueryExpansionService.ExpandedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 搜索服务：负责查询词分析、同义词/模糊扩展、游标分页和 BM25 查询编排。
 */
@Service
@RequiredArgsConstructor
public class ArticleSearchService {

    private final AnalyzerService analyzerService;

    private final ArticleSearchMapper articleSearchMapper;

    private final GlobalStatsService globalStatsService;

    private final SearchProperties searchProperties;

    private final QueryExpansionService queryExpansionService;

    private final ObjectMapper objectMapper;

    /**
     * 兼容旧调用：默认关闭模糊搜索，使用页码分页。
     */
    public ArticleSearchResponse search(String query, String mode, int page, int size) {
        return search(query, mode, page, size, false, null);
    }

    /**
     * 执行关键词搜索。
     *
     * @param query       原始查询词
     * @param mode        OR 或 AND
     * @param page        页码，从 0 开始；searchAfter 非空时忽略
     * @param size        每页条数
     * @param fuzzy       是否启用模糊候选词扩展
     * @param searchAfter search_after 游标，null 表示第一页
     */
    public ArticleSearchResponse search(String query, String mode, int page, int size,
                                        boolean fuzzy, String searchAfter) {
        long startNanos = System.nanoTime();
        boolean andMode = parseMode(mode);

        List<String> originalTerms = analyzerService.analyzeAndFilter(query)
                .stream()
                .distinct()
                .limit(searchProperties.getMaxQueryTerms())
                .collect(Collectors.toList());

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), searchProperties.getMaxPageSize());

        if (originalTerms.isEmpty()) {
            return new ArticleSearchResponse(0L, safePage, safeSize, elapsedMs(startNanos), List.of(), null);
        }

        // global_stats 是缓存，文章变更后通过 dirty 标记触发重建
        globalStatsService.ensureFresh();

        LocalDateTime cutoff = searchProperties.getRecentDays() > 0
                ? LocalDateTime.now().minusDays(searchProperties.getRecentDays())
                : null;

        ExpandedQuery expandedQuery = queryExpansionService.expand(originalTerms, fuzzy, cutoff);
        SearchAfterToken afterToken = decodeSearchAfter(searchAfter);

        ArticleSearchQuery searchQuery = ArticleSearchQuery.builder()
                .terms(expandedQuery.terms())
                .termGroups(expandedQuery.termGroups())
                .termGroupCount(expandedQuery.termGroups().size())
                .andMode(andMode)
                .cutoff(cutoff)
                .limit(safeSize + 1)
                .offset(afterToken == null ? (long) safePage * safeSize : 0L)
                .searchAfterMode(afterToken != null)
                .afterScore(afterToken == null ? null : afterToken.score())
                .afterUpdatedAt(afterToken == null ? null : afterToken.updatedAt())
                .afterId(afterToken == null ? null : afterToken.id())
                .k1(searchProperties.getK1())
                .b(searchProperties.getB())
                .titleWeight(searchProperties.getTitleWeight())
                .contentWeight(searchProperties.getContentWeight())
                .snippetLength(searchProperties.getSnippetLength())
                .build();

        List<ArticleSearchHit> fetchedItems = articleSearchMapper.search(searchQuery);
        boolean hasMore = fetchedItems.size() > safeSize;
        List<ArticleSearchHit> items = hasMore
                ? fetchedItems.subList(0, safeSize)
                : fetchedItems;
        long total = articleSearchMapper.count(searchQuery);

        String nextSearchAfter = hasMore && !items.isEmpty()
                ? encodeSearchAfter(items.get(items.size() - 1))
                : null;
        return new ArticleSearchResponse(total, safePage, safeSize, elapsedMs(startNanos), items, nextSearchAfter);
    }

    private boolean parseMode(String mode) {
        if (mode == null || mode.isBlank() || "OR".equalsIgnoreCase(mode)) {
            return false;
        }
        if ("AND".equalsIgnoreCase(mode)) {
            return true;
        }
        throw new IllegalArgumentException("mode 只支持 OR 或 AND");
    }

    private SearchAfterToken decodeSearchAfter(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            String json = new String(Base64.getUrlDecoder().decode(value), java.nio.charset.StandardCharsets.UTF_8);
            SearchAfterToken token = objectMapper.readValue(json, SearchAfterToken.class);
            if (token.score() == null || !Double.isFinite(token.score())
                    || token.updatedAt() == null || token.id() == null || token.id().isBlank()) {
                throw new IllegalArgumentException("searchAfter 游标内容不完整");
            }
            return token;
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalArgumentException("searchAfter 游标格式无效", exception);
        }
    }

    private String encodeSearchAfter(ArticleSearchHit hit) {
        SearchAfterToken token = new SearchAfterToken(hit.getScore(), hit.getUpdatedAt(), hit.getId());
        try {
            byte[] json = objectMapper.writeValueAsBytes(token);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(json);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("无法生成 searchAfter 游标", exception);
        }
    }

    private long elapsedMs(long startNanos) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
    }

    private record SearchAfterToken(Double score, LocalDateTime updatedAt, String id) {
    }
}
