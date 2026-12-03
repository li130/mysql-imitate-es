package com.wuuees.pea.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 搜索 Mapper 的内部查询参数。
 */
@Data
@Builder
public class ArticleSearchQuery {

    /** 归一化并去重后的查询词 */
    private List<String> terms;

    /** true=AND，false=OR */
    private boolean andMode;

    /** 每个原始查询词扩展后的词组，AND 模式按组匹配 */
    private List<List<String>> termGroups;

    /** 原始查询词分组数量 */
    private int termGroupCount;

    /** 搜索窗口起点，null 表示不限时间 */
    private LocalDateTime cutoff;

    private int limit;

    private long offset;

    /** 是否使用 search_after 游标分页 */
    private boolean searchAfterMode;

    /** 游标上一页最后一条记录的 BM25 分数 */
    private Double afterScore;

    /** 游标上一页最后一条记录的更新时间 */
    private LocalDateTime afterUpdatedAt;

    /** 游标上一页最后一条记录的 ID */
    private String afterId;

    private double k1;

    private double b;

    private double titleWeight;

    private double contentWeight;

    private int snippetLength;
}
