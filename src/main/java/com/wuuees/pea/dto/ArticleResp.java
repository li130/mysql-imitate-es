package com.wuuees.pea.dto;

import com.wuuees.pea.domain.Article;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 文章详情响应。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ArticleResp {

    private String id;

    private String title;

    private String content;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public static ArticleResp from(Article article) {
        return new ArticleResp(
                article.getId(),
                article.getTitle(),
                article.getContent(),
                article.getCreatedAt(),
                article.getUpdatedAt()
        );
    }
}
