package com.wuuees.pea.service;

import cn.hutool.core.util.IdUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.wuuees.pea.domain.Article;
import com.wuuees.pea.dto.ArticleReq;
import com.wuuees.pea.exception.ResourceNotFoundException;
import com.wuuees.pea.mapper.ArticleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 文章业务服务：只做文章状态变化和事务编排。
 */
@Service
@RequiredArgsConstructor
public class ArticleService extends ServiceImpl<ArticleMapper, Article> {

    private final ArticleIndexService articleIndexService;

    private final GlobalStatsService globalStatsService;

    /**
     * 新增文章并建立索引。
     */
    @Transactional(rollbackFor = Exception.class)
    public Article create(ArticleReq request) {
        LocalDateTime now = LocalDateTime.now();

        Article article = new Article();
        article.setId(IdUtil.fastSimpleUUID());
        article.setTitle(request.getTitle());
        article.setContent(request.getContent());
        article.setCreatedAt(now);
        article.setUpdatedAt(now);
        save(article);

        articleIndexService.rebuildIndex(article);
        globalStatsService.markDirty();
        return article;
    }

    /**
     * 修改文章并重建该文章的索引。
     */
    @Transactional(rollbackFor = Exception.class)
    public Article update(String id, ArticleReq request) {
        Article article = getExisting(id);
        article.setTitle(request.getTitle());
        article.setContent(request.getContent());
        article.setUpdatedAt(LocalDateTime.now());
        updateById(article);

        articleIndexService.rebuildIndex(article);
        globalStatsService.markDirty();
        return article;
    }

    /**
     * 删除文章、倒排记录和文档统计。
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(String id) {
        Article article = getExisting(id);
        removeById(article.getId());
        articleIndexService.deleteIndex(article.getId());
        globalStatsService.markDirty();
    }

    /**
     * 查询文章详情。
     */
    @Transactional(readOnly = true)
    public Article getExisting(String id) {
        Article article = getById(id);
        if (article == null) {
            throw new ResourceNotFoundException("文章不存在: " + id);
        }
        return article;
    }
}
