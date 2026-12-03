package com.wuuees.pea.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 搜索相关配置。
 */
@Data
@ConfigurationProperties(prefix = "app.search")
public class SearchProperties {

    /** BM25 词频饱和参数，常用值 1.2 */
    private double k1 = 1.2D;

    /** BM25 文档长度归一化参数，常用值 0.75 */
    private double b = 0.75D;

    /** 标题字段权重 */
    private double titleWeight = 3.0D;

    /** 正文字段权重 */
    private double contentWeight = 1.0D;

    /**
     * 最近多少天参与搜索和全局统计。
     * 0 表示不限制时间，使用全量文章。
     */
    private int recentDays = 30;

    /** 全局统计缓存有效期，单位分钟 */
    private int statsCacheMinutes = 5;

    /** 全局统计定时重建表达式 */
    private String statsRefreshCron = "0 0 3 * * ?";

    /** 单页最大条数 */
    private int maxPageSize = 100;

    /** 一次查询最多保留的查询词数量 */
    private int maxQueryTerms = 16;

    /** 搜索摘要长度 */
    private int snippetLength = 240;

    /** 是否允许请求开启模糊匹配；默认配置只提供能力，不自动扩大查询 */
    private boolean fuzzyEnabled = true;

    /** 模糊匹配最大编辑距离，1 或 2 */
    private int fuzzyMaxEdits = 2;

    /** 小于该长度的词不做模糊扩展 */
    private int fuzzyMinTermLength = 3;

    /** 模糊匹配必须相同的前缀长度 */
    private int fuzzyPrefixLength = 1;

    /** 每个原始查询词最多扩展出的模糊候选词数量 */
    private int fuzzyMaxCandidates = 20;

    /** 一次查询最多保留的扩展词总数 */
    private int maxExpandedTerms = 64;

    /** 模糊候选词典的最大扫描行数 */
    private int fuzzyDictionaryLimit = 50000;

    /** 同义词分组，每个元素是逗号分隔的一组词，例如 jvm,java,虚拟机 */
    private List<String> synonymGroups = new ArrayList<>();
}
