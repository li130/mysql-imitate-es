package com.wuuees.pea.service;

import com.wuuees.pea.config.AnalyzerProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AnalyzerServiceTest {

    private AnalyzerService analyzerService;

    @BeforeEach
    void setUp() {
        AnalyzerProperties properties = new AnalyzerProperties();
        properties.setMaxTermLength(64);
        properties.setDropSingleCjkChar(true);
        analyzerService = new AnalyzerService(properties);
        analyzerService.init();
    }

    @Test
    void shouldNormalizeEnglishToLowerCaseAndKeepFrequency() {
        List<String> terms = analyzerService.analyzeAndFilter("Spring spring Boot");

        assertThat(terms).contains("spring", "boot");
        Map<String, Integer> frequency = analyzerService.countFrequency(terms);
        assertThat(frequency.get("spring")).isGreaterThanOrEqualTo(2);
    }

    @Test
    void shouldFilterStopwordsAndCjkSingleChar() {
        List<String> terms = analyzerService.analyzeAndFilter("这是 Java 的框架 书");

        assertThat(terms).doesNotContain("的", "是", "书");
        assertThat(terms).contains("java");
    }

    @Test
    void shouldKeepCjkSingleCharWhenDisabled() {
        AnalyzerProperties properties = new AnalyzerProperties();
        properties.setDropSingleCjkChar(false);
        AnalyzerService keepSingleChar = new AnalyzerService(properties);
        keepSingleChar.init();

        assertThat(keepSingleChar.analyzeAndFilter("书")).contains("书");
    }
}
