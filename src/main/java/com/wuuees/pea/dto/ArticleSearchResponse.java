package com.wuuees.pea.dto;

import java.util.List;

/**
 * 搜索结果。
 */
public record ArticleSearchResponse(
        long total,
        int page,
        int size,
        long tookMs,
        List<ArticleSearchHit> items,
        String nextSearchAfter
) {
}
