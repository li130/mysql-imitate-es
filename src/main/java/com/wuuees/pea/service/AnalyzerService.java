package com.wuuees.pea.service;

import cn.hutool.core.collection.IterUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.extra.tokenizer.Result;
import cn.hutool.extra.tokenizer.TokenizerEngine;
import cn.hutool.extra.tokenizer.TokenizerUtil;
import cn.hutool.extra.tokenizer.Word;
import com.wuuees.pea.config.AnalyzerProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 文本分析服务：写入和查询共用同一套分词、过滤和归一化规则。
 * 只要这里规则发生变化，就必须重建历史倒排索引。
 */
@Service
@RequiredArgsConstructor
public class AnalyzerService {

    /**
     * 内置停用词。业务词不要放进来，否则会永久搜不到。
     */
    private static final Set<String> BUILT_IN_STOPWORDS = Set.of(
            "的", "了", "是", "在", "和", "也", "就", "都", "而", "及", "与", "着", "或",
            "一个", "一种", "一些", "这个", "那个", "这些", "那些", "可以", "进行",
            "the", "a", "an", "of", "to", "and", "or", "is", "are", "was", "were",
            "in", "on", "for", "with", "as", "by", "at", "from", "that", "this"
    );

    private final AnalyzerProperties analyzerProperties;

    private Set<String> stopwords;

    @PostConstruct
    public void init() {
        Set<String> merged = new HashSet<>(BUILT_IN_STOPWORDS);
        for (String word : analyzerProperties.getExtraStopwords()) {
            if (StrUtil.isNotBlank(word)) {
                merged.add(word.trim().toLowerCase(Locale.ROOT));
            }
        }
        this.stopwords = Collections.unmodifiableSet(merged);
    }

    /**
     * 分词 → 过滤 → 小写归一化，返回保留重复项的 token 列表。
     * 该列表的长度直接作为 article_stats.doc_length。
     */
    public List<String> analyzeAndFilter(String text) {
        if (StrUtil.isEmpty(text)) {
            return Collections.emptyList();
        }

        TokenizerEngine engine = TokenizerUtil.createEngine();
        Result parseText = engine.parse(text);
        List<String> wordList = IterUtil.toList((Iterable<Word>) parseText)
                .stream()
                .map(Word::getText)
                .collect(Collectors.toList());

        List<String> result = new ArrayList<>(wordList.size());
        for (String rawWord : wordList) {
            if (rawWord == null) {
                continue;
            }
            String term = rawWord.trim().toLowerCase(Locale.ROOT);
            if (term.isEmpty()) {
                continue;
            }
            if (term.length() > analyzerProperties.getMaxTermLength()) {
                continue;
            }
            if (isStopword(term)) {
                continue;
            }
            if (shouldDropSingleChar(term)) {
                continue;
            }
            result.add(term);
        }
        return result;
    }

    /**
     * 统计词频。输入必须是 analyzeAndFilter 的输出。
     */
    public Map<String, Integer> countFrequency(List<String> terms) {
        Map<String, Integer> frequency = new HashMap<>();
        for (String term : terms) {
            frequency.merge(term, 1, Integer::sum);
        }
        return frequency;
    }

    private boolean isStopword(String term) {
        return stopwords.contains(term);
    }

    private boolean shouldDropSingleChar(String term) {
        if (!analyzerProperties.isDropSingleCjkChar() || term.length() != 1) {
            return false;
        }
        char c = term.charAt(0);
        return c >= 0x4E00 && c <= 0x9FFF;
    }
}
