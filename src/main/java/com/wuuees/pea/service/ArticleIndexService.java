package com.wuuees.pea.service;

import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.wuuees.pea.constant.ArticleField;
import com.wuuees.pea.domain.Article;
import com.wuuees.pea.domain.ArticleInvertedIndex;
import com.wuuees.pea.domain.ArticleStats;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 文章索引构建服务：只负责倒排索引和文档长度统计，不处理 HTTP 和搜索。
 */
@Service
@RequiredArgsConstructor
public class ArticleIndexService {

    private final AnalyzerService analyzerService;

    private final ArticleInvertedIndexService invertedIndexService;

    private final ArticleStatsService articleStatsService;

    private final ObjectMapper objectMapper;

    /**
     * 全量重建一篇文章的索引。新增和修改文章都调用该方法。
     * 必须在 ArticleService 的事务中调用，保证文章和索引一起提交或回滚。
     */
    @Transactional(rollbackFor = Exception.class)
    public void rebuildIndex(Article article) {
        deleteIndex(article.getId());

        indexField(article.getId(), ArticleField.TITLE, article.getTitle());
        indexField(article.getId(), ArticleField.CONTENT, article.getContent());
    }

    /**
     * 删除一篇文章的全部倒排记录和长度统计。
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteIndex(String articleId) {
        invertedIndexService.remove(
                new LambdaQueryWrapper<ArticleInvertedIndex>()
                        .eq(ArticleInvertedIndex::getArticleId, articleId)
        );
        articleStatsService.remove(
                new LambdaQueryWrapper<ArticleStats>()
                        .eq(ArticleStats::getArticleId, articleId)
        );
    }

    private void indexField(String articleId, byte field, String text) {
        List<String> terms = analyzerService.analyzeAndFilter(text);
        Map<String, Integer> frequency = analyzerService.countFrequency(terms);
        Map<String, List<Integer>> positions = collectPositions(terms);

        List<ArticleInvertedIndex> postings = new ArrayList<>(frequency.size());
        frequency.forEach((term, termFreq) -> {
            ArticleInvertedIndex posting = new ArticleInvertedIndex();
            posting.setId(IdUtil.fastSimpleUUID());
            posting.setTerm(term);
            posting.setArticleId(articleId);
            posting.setField(field);
            posting.setTermFreq(termFreq);
            posting.setPositions(writePositions(positions.get(term)));
            postings.add(posting);
        });
        if (!postings.isEmpty()) {
            invertedIndexService.saveBatch(postings);
        }

        ArticleStats stats = new ArticleStats();
        stats.setArticleId(articleId);
        stats.setField(field);
        stats.setDocLength(terms.size());
        articleStatsService.save(stats);
    }

    /**
     * 记录每个词在字段 token 序列中的位置，位置从 0 开始。
     */
    private Map<String, List<Integer>> collectPositions(List<String> terms) {
        Map<String, List<Integer>> positions = new LinkedHashMap<>();
        for (int index = 0; index < terms.size(); index++) {
            positions.computeIfAbsent(terms.get(index), key -> new ArrayList<>()).add(index);
        }
        return positions;
    }

    /**
     * positions 使用 JSON 数组保存，例如 [0,3,7]，便于后续短语查询。
     */
    private String writePositions(List<Integer> positions) {
        try {
            return objectMapper.writeValueAsString(positions);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("无法序列化词项位置: " + positions, exception);
        }
    }
}
