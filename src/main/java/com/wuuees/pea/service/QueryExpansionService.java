package com.wuuees.pea.service;

import com.wuuees.pea.config.SearchProperties;
import com.wuuees.pea.mapper.ArticleInvertedIndexMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 查询扩展服务：负责同义词扩展和模糊候选词扩展。
 * 扩展前的每个原始词作为一个匹配组，保证 AND 模式仍要求每个原始词都命中。
 */
@Service
@RequiredArgsConstructor
public class QueryExpansionService {

    private final AnalyzerService analyzerService;

    private final ArticleInvertedIndexMapper invertedIndexMapper;

    private final SearchProperties searchProperties;

    private Map<String, Set<String>> synonymMap = Map.of();

    @PostConstruct
    public void init() {
        Map<String, Set<String>> synonyms = new LinkedHashMap<>();
        for (String groupConfig : searchProperties.getSynonymGroups()) {
            if (groupConfig == null || groupConfig.isBlank()) {
                continue;
            }
            Set<String> group = new LinkedHashSet<>();
            for (String word : groupConfig.split(",")) {
                group.addAll(analyzerService.analyzeAndFilter(word));
            }
            if (group.size() < 2) {
                continue;
            }
            for (String term : group) {
                synonyms.computeIfAbsent(term, key -> new LinkedHashSet<>()).addAll(group);
            }
        }
        this.synonymMap = Map.copyOf(synonyms);
    }

    /**
     * 扩展查询词。fuzzy=true 时，从当前窗口的倒排词典中查找编辑距离内的候选词。
     */
    public ExpandedQuery expand(List<String> originalTerms, boolean fuzzy, LocalDateTime cutoff) {
        if (fuzzy && !searchProperties.isFuzzyEnabled()) {
            throw new IllegalArgumentException("模糊搜索当前未启用");
        }

        List<String> dictionary = fuzzy ? loadDictionary(cutoff) : List.of();
        List<List<String>> groups = new ArrayList<>(originalTerms.size());
        // 先保留全部原始词，避免前一个词的扩展占满配额后，后续原始词在 AND 模式下被丢弃。
        Set<String> allTerms = new LinkedHashSet<>(originalTerms);

        for (String original : originalTerms) {
            Set<String> group = new LinkedHashSet<>();
            group.add(original);
            group.addAll(synonymMap.getOrDefault(original, Set.of()));

            if (fuzzy && original.length() >= searchProperties.getFuzzyMinTermLength()) {
                group.addAll(findFuzzyCandidates(original, dictionary));
            }

            List<String> limitedGroup = new ArrayList<>();
            for (String term : group) {
                if (allTerms.contains(term)) {
                    limitedGroup.add(term);
                } else if (allTerms.size() < searchProperties.getMaxExpandedTerms()) {
                    allTerms.add(term);
                    limitedGroup.add(term);
                }
            }
            groups.add(List.copyOf(limitedGroup));
        }
        return new ExpandedQuery(List.copyOf(allTerms), groups);
    }

    private List<String> loadDictionary(LocalDateTime cutoff) {
        return invertedIndexMapper.selectDictionaryTerms(
                cutoff,
                searchProperties.getFuzzyMinTermLength(),
                searchProperties.getFuzzyDictionaryLimit()
        );
    }

    private List<String> findFuzzyCandidates(String original, List<String> dictionary) {
        int maxEdits = Math.max(0, Math.min(2, searchProperties.getFuzzyMaxEdits()));
        int prefixLength = Math.max(0, searchProperties.getFuzzyPrefixLength());
        String prefix = original.substring(0, Math.min(prefixLength, original.length()));

        return dictionary.stream()
                .filter(term -> term.startsWith(prefix))
                .filter(term -> Math.abs(term.length() - original.length()) <= maxEdits)
                .map(term -> new Candidate(term, boundedLevenshtein(original, term, maxEdits)))
                .filter(candidate -> candidate.distance <= maxEdits)
                .sorted(Comparator.comparingInt((Candidate candidate) -> candidate.distance)
                        .thenComparing(candidate -> candidate.term))
                .limit(searchProperties.getFuzzyMaxCandidates())
                .map(candidate -> candidate.term)
                .toList();
    }

    /**
     * 带最大距离提前退出的 Levenshtein 编辑距离。
     */
    private int boundedLevenshtein(String left, String right, int maxDistance) {
        if (left.equals(right)) {
            return 0;
        }
        if (Math.abs(left.length() - right.length()) > maxDistance) {
            return maxDistance + 1;
        }
        if (left.length() > right.length()) {
            String temp = left;
            left = right;
            right = temp;
        }

        int[] previous = new int[left.length() + 1];
        int[] current = new int[left.length() + 1];
        for (int i = 0; i <= left.length(); i++) {
            previous[i] = i;
        }

        for (int row = 1; row <= right.length(); row++) {
            current[0] = row;
            int rowMin = current[0];
            char rightChar = right.charAt(row - 1);
            for (int column = 1; column <= left.length(); column++) {
                int substitutionCost = left.charAt(column - 1) == rightChar ? 0 : 1;
                current[column] = Math.min(
                        Math.min(current[column - 1] + 1, previous[column] + 1),
                        previous[column - 1] + substitutionCost
                );
                rowMin = Math.min(rowMin, current[column]);
            }
            if (rowMin > maxDistance) {
                return maxDistance + 1;
            }
            int[] temp = previous;
            previous = current;
            current = temp;
        }
        return previous[left.length()];
    }

    private record Candidate(String term, int distance) {
    }

    /**
     * @param terms       去重后的扩展词平铺列表，用于 SQL IN
     * @param termGroups  每个原始查询词对应的扩展词组，用于 AND 分组匹配
     */
    public record ExpandedQuery(List<String> terms, List<List<String>> termGroups) {
    }
}
