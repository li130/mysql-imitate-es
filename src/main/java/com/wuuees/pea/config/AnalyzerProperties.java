package com.wuuees.pea.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * 分词和过滤配置。
 */
@Data
@ConfigurationProperties(prefix = "app.analyzer")
public class AnalyzerProperties {

    /** term 最大长度，需要与数据库字段长度保持一致 */
    private int maxTermLength = 64;

    /** 是否过滤中文单字。关闭后支持“书”“人”等单字搜索 */
    private boolean dropSingleCjkChar = true;

    /** 额外停用词，会和内置停用词合并 */
    private List<String> extraStopwords = new ArrayList<>();
}
