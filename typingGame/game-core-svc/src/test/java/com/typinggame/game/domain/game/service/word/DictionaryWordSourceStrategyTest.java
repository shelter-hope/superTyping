package com.typinggame.game.domain.game.service.word;

import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.service.rule.DifficultyRule;
import com.typinggame.game.domain.game.service.rule.RuleConfigProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 词库模式取词策略：自定义/系统词池合并、非法词过滤、词池为空回落自适应策略。
 * 抽样本身由 WordDrawTest 覆盖，这里只校验入口编排。
 */
class DictionaryWordSourceStrategyTest {

    private final WordSource wordSource = mock(WordSource.class);
    private final EndlessAdaptiveWordSourceStrategy fallbackStrategy = mock(EndlessAdaptiveWordSourceStrategy.class);
    private final RuleConfigProvider ruleConfigProvider = mock(RuleConfigProvider.class);
    private DictionaryWordSourceStrategy strategy;

    @BeforeEach
    void setUp() {
        strategy = new DictionaryWordSourceStrategy(wordSource, fallbackStrategy, ruleConfigProvider);
        when(ruleConfigProvider.difficultyFor(7)).thenReturn(new DifficultyRule());
    }

    @Test
    void supportsOnlyWordSourceMode() {
        assertTrue(strategy.supports(GameMode.WORD_SOURCE));
        assertFalse(strategy.supports(GameMode.ENDLESS_ADAPT));
    }

    @Test
    void mergesCustomAndActiveSystemWordsAndFiltersInvalid() {
        WordSourceContext context = context(5);
        when(wordSource.allowedCustomDictIds(any(), eq(7))).thenReturn(List.of(1));
        when(wordSource.customWords(List.of(1))).thenReturn(List.of(
                new WordSource.WordEntry("apple", 2),
                new WordSource.WordEntry("  ", 1),
                new WordSource.WordEntry("x".repeat(51), 1),
                new WordSource.WordEntry(null, 1)));
        // 请求 [2,3] 但只有 2 处于启用状态：停用词库不得取词
        when(wordSource.activeSystemDictIds(any())).thenReturn(List.of(2));
        when(wordSource.systemWords(List.of(2))).thenReturn(List.of(
                new WordSource.WordEntry("banana", null)));

        List<String> words = strategy.generateWords(context);

        assertEquals(5, words.size());
        assertTrue(words.stream().allMatch(word -> word.equals("apple") || word.equals("banana")));
        verify(fallbackStrategy, never()).generateWords(any());
    }

    @Test
    void fallsBackWhenPoolIsEmpty() {
        WordSourceContext context = context(3);
        when(wordSource.allowedCustomDictIds(any(), eq(7))).thenReturn(List.of());
        when(wordSource.activeSystemDictIds(any())).thenReturn(List.of());
        List<String> fallback = List.of("fallback");
        when(fallbackStrategy.generateWords(context)).thenReturn(fallback);

        assertEquals(fallback, strategy.generateWords(context));
        verify(wordSource, never()).customWords(anyList());
        verify(wordSource, never()).systemWords(anyList());
    }

    private static WordSourceContext context(int count) {
        return new WordSourceContext(7, GameMode.WORD_SOURCE, count, 3,
                List.of("a"), List.of("lower"), List.of(1), List.of(2, 3));
    }
}
