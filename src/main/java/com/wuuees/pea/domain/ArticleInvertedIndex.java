package com.wuuees.pea.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 倒排索引表 article_inverted_index。
 */
@Data
@TableName("article_inverted_index")
public class ArticleInvertedIndex {

    /** 主键，字符串 UUID，由应用层生成 */
    @TableId(type = IdType.INPUT)
    private String id;

    /** 分词后的词项 */
    @TableField("term")
    private String term;

    /** 文章 ID */
    @TableField("article_id")
    private String articleId;

    /** 字段编号：1=标题，2=正文 */
    @TableField("field")
    private Byte field;

    /** 该词在当前文章当前字段中出现的次数 */
    @TableField("term_freq")
    private Integer termFreq;

    /** 词位置 JSON 数组，例如 [0,3,7]，从 0 开始 */
    @TableField("positions")
    private String positions;
}
