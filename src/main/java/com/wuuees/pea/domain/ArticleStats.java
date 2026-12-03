package com.wuuees.pea.domain;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 每篇文章每个字段的长度统计。
 * 联合主键为 (article_id, field)，因此不要使用 MyBatis-Plus 的单主键方法。
 */
@Data
@TableName("article_stats")
public class ArticleStats {

    /** 文章 ID */
    @TableField("article_id")
    private String articleId;

    /** 字段编号：1=标题，2=正文 */
    @TableField("field")
    private Byte field;

    /** 该字段分词后的 token 总数，包含重复词 */
    @TableField("doc_length")
    private Integer docLength;
}
