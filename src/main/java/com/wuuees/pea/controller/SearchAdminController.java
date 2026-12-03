package com.wuuees.pea.controller;

import com.wuuees.pea.domain.GlobalStats;
import com.wuuees.pea.service.GlobalStatsService;
import com.wuuees.pea.service.SearchReindexService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 搜索运维接口。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin/search")
public class SearchAdminController {

    private final SearchReindexService searchReindexService;

    private final GlobalStatsService globalStatsService;

    /**
     * 查询标题和正文的 BM25 全局统计缓存。
     */
    @GetMapping("/stats")
    public List<GlobalStats> stats() {
        return globalStatsService.listStats();
    }

    /**
     * 立即从 article_stats 重建全局统计缓存。
     */
    @PostMapping("/stats/rebuild")
    public List<GlobalStats> rebuildStats() {
        globalStatsService.rebuild();
        return globalStatsService.listStats();
    }

    /**
     * 全量重建文章倒排索引，可回填历史 positions 数据。
     */
    @PostMapping("/reindex")
    public ReindexResponse reindex(@RequestParam(value = "batchSize", defaultValue = "200") int batchSize) {
        long count = searchReindexService.reindexAll(batchSize);
        return new ReindexResponse(count);
    }

    public record ReindexResponse(long reindexed) {
    }
}
