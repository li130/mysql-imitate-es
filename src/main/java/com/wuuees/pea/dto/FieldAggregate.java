package com.wuuees.pea.dto;

import lombok.Data;

/**
 * article_stats 按字段聚合后的结果，用于重建 global_stats。
 */
@Data
public class FieldAggregate {

    private Byte field;

    private Long totalDocs;

    private Long sumDocLen;
}
