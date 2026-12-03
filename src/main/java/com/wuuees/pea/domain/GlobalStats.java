package com.wuuees.pea.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * BM25 全局统计缓存。表内固定只有标题、正文两行，由 article_stats 定期重建。
 */
@Data
@TableName("global_stats")
public class GlobalStats {

    /** 字段编号：1=标题，2=正文 */
    @TableId(type = IdType.INPUT)
    private Byte field;

    /** 文档总数 N */
    @TableField("total_docs")
    private Long totalDocs;

    /** 文档长度总和 */
    @TableField("sum_doc_len")
    private Long sumDocLen;

    /** 平均文档长度 avgdl */
    @TableField("avg_doc_len")
    private Double avgDocLen;
}
