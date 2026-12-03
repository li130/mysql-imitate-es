package com.wuuees.pea.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 单条搜索命中结果。snippet 是正文摘要，不是完整正文。
 */
@Data
public class ArticleSearchHit {

    private String id;

    private String title;

    private String snippet;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /** BM25 分数 */
    private Double score;
}
