package com.wuuees.pea.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.wuuees.pea.domain.Article;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 搜索索引维护服务：用于历史数据批量回填 positions 或修复索引。
 */
@Service
@RequiredArgsConstructor
public class SearchReindexService {

    private final ArticleService articleService;

    private final ArticleIndexService articleIndexService;

    private final GlobalStatsService globalStatsService;

    /**
     * 按主键分批扫描文章，避免一次性把全部历史数据加载到内存。
     *
     * @param batchSize 每批文章数量
     * @return 重建索引的文章总数
     */
    public long reindexAll(int batchSize) {
        int safeBatchSize = Math.min(Math.max(batchSize, 1), 1000);
        long total = 0L;
        String lastId = null;

        while (true) {
            LambdaQueryWrapper<Article> wrapper = new LambdaQueryWrapper<Article>()
                    .orderByAsc(Article::getId)
                    .last("LIMIT " + safeBatchSize);
            if (lastId != null) {
                wrapper.gt(Article::getId, lastId);
            }

            List<Article> articles = articleService.list(wrapper);
            if (articles.isEmpty()) {
                break;
            }
            for (Article article : articles) {
                articleIndexService.rebuildIndex(article);
                total++;
            }
            lastId = articles.get(articles.size() - 1).getId();
            if (articles.size() < safeBatchSize) {
                break;
            }
        }

        globalStatsService.markDirty();
        return total;
    }
}
