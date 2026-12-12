package com.typinggame.game.domain.game.service.impl;

import com.typinggame.dto.game.GameAdjustParam;
import com.typinggame.dto.game.GameRecommendDTO;
import com.typinggame.dto.stats.TrainingSuggestionDTO;
import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.service.CharacterConfigService;
import com.typinggame.game.domain.game.service.word.WordSourceContext;
import com.typinggame.game.domain.game.service.word.WordSourceSelector;
import com.typinggame.game.domain.game.service.word.WordSourceStrategy;
import com.typinggame.game.domain.model.service.DifficultyModelService;
import com.typinggame.game.domain.stats.service.StatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 赛前推荐编排护栏：难度投影与词源生成只做组装；
 * 建议缺失/易错字为空时降级为空列表，易错字上限 10 且过滤空白。
 */
class RecommendationServiceImplTest {

    private static final Integer USER_ID = 7;

    private StatsService statsService;
    private DifficultyModelService difficultyModelService;
    private CharacterConfigService characterConfigService;
    private WordSourceSelector wordSourceSelector;
    private WordSourceStrategy strategy;
    private RecommendationServiceImpl service;

    @BeforeEach
    void setUp() {
        statsService = mock(StatsService.class);
        difficultyModelService = mock(DifficultyModelService.class);
        characterConfigService = mock(CharacterConfigService.class);
        wordSourceSelector = mock(WordSourceSelector.class);
        strategy = mock(WordSourceStrategy.class);
        service = new RecommendationServiceImpl(statsService, difficultyModelService,
                characterConfigService, wordSourceSelector);
        when(characterConfigService.resolveCharTypes(USER_ID, GameMode.ENDLESS_ADAPT)).thenReturn(List.of("lower"));
        when(wordSourceSelector.select(GameMode.ENDLESS_ADAPT)).thenReturn(strategy);
        when(strategy.generateWords(any(WordSourceContext.class))).thenReturn(List.of("ab", "cd"));
    }

    @Test
    void recommendationMapsSuggestionAndAdjustParam() {
        when(statsService.getTrainingSuggestions(USER_ID)).thenReturn(suggestionWithFocusChars(focusChars()));
        when(difficultyModelService.project(USER_ID, GameMode.ENDLESS_ADAPT, 1, null)).thenReturn(adjustParam());

        GameRecommendDTO dto = service.getRecommend(USER_ID, "endless");

        assertEquals(List.of("c0", "c1", "c2", "c3", "c4", "c5", "c6", "c7", "c8", "c9"), dto.getFocusChars());
        assertEquals(1.8, dto.getSuggestedBaseSpeed());
        assertEquals("endless", dto.getSuggestedMode());
        assertEquals(List.of("ab", "cd"), dto.getPreviewWords());
        assertEquals("先练易错键位", dto.getSummary());
        assertEquals(12, dto.getSuggestedMonsterCount());
        assertEquals(4, dto.getSuggestedAvgStringLength());
        assertEquals(50, dto.getSuggestedNormalRatio());
        assertEquals(20, dto.getSuggestedAttackRatio());
        assertEquals(15, dto.getSuggestedEvasiveRatio());
        assertEquals(15, dto.getSuggestedSmartRatio());
        assertEquals(new BigDecimal("0.62"), dto.getCurrentDifficulty());
    }

    @Test
    void wordSourceContextCarriesSelectionInputs() {
        when(statsService.getTrainingSuggestions(USER_ID)).thenReturn(suggestionWithFocusChars(List.of(
                new TrainingSuggestionDTO.CharSuggestionItem("q", 3, 80.0, "lower"))));
        when(difficultyModelService.project(USER_ID, GameMode.ENDLESS_ADAPT, 1, null)).thenReturn(adjustParam());

        service.getRecommend(USER_ID, "endless");

        ArgumentCaptor<WordSourceContext> captor = ArgumentCaptor.forClass(WordSourceContext.class);
        verify(strategy).generateWords(captor.capture());
        WordSourceContext context = captor.getValue();
        assertEquals(USER_ID, context.getUserId());
        assertEquals(GameMode.ENDLESS_ADAPT, context.getGameMode());
        assertEquals(8, context.getCount());
        assertEquals(3, context.getLength());
        assertEquals(List.of("q"), context.getFocusChars());
        assertEquals(List.of("lower"), context.getCharTypes());
        // 上下文构造器会把 null 词库归一为空集合，表示「当前模式不限词库」
        assertTrue(context.getCustomDictIds().isEmpty());
        assertTrue(context.getSystemDictIds().isEmpty());
    }

    @Test
    void missingSuggestionDegradesToEmptyFocusAndNullSummary() {
        when(statsService.getTrainingSuggestions(USER_ID)).thenReturn(null);
        when(difficultyModelService.project(USER_ID, GameMode.ENDLESS_ADAPT, 1, null)).thenReturn(adjustParam());

        GameRecommendDTO dto = service.getRecommend(USER_ID, null);

        assertTrue(dto.getFocusChars().isEmpty());
        assertNull(dto.getSummary());
        assertEquals("endless", dto.getSuggestedMode());
    }

    @Test
    void nullFocusCharsDegradesToEmpty() {
        TrainingSuggestionDTO suggestion = new TrainingSuggestionDTO();
        suggestion.setSummary("无易错字");
        when(statsService.getTrainingSuggestions(USER_ID)).thenReturn(suggestion);
        when(difficultyModelService.project(USER_ID, GameMode.ENDLESS_ADAPT, 1, null)).thenReturn(adjustParam());

        GameRecommendDTO dto = service.getRecommend(USER_ID, "endless");

        assertTrue(dto.getFocusChars().isEmpty());
        assertEquals("无易错字", dto.getSummary());
    }

    @Test
    void dictionaryModeUsesMappedEnumForProjectionAndSelector() {
        when(statsService.getTrainingSuggestions(USER_ID)).thenReturn(null);
        when(difficultyModelService.project(USER_ID, GameMode.WORD_SOURCE, 1, null)).thenReturn(adjustParam());
        when(characterConfigService.resolveCharTypes(USER_ID, GameMode.WORD_SOURCE)).thenReturn(List.of("chinese"));
        when(wordSourceSelector.select(GameMode.WORD_SOURCE)).thenReturn(strategy);
        when(strategy.generateWords(any(WordSourceContext.class))).thenReturn(List.of("你好"));

        GameRecommendDTO dto = service.getRecommend(USER_ID, "dictionary");

        assertEquals("dictionary", dto.getSuggestedMode());
        verify(difficultyModelService).project(USER_ID, GameMode.WORD_SOURCE, 1, null);
        verify(wordSourceSelector).select(GameMode.WORD_SOURCE);
    }

    private List<TrainingSuggestionDTO.CharSuggestionItem> focusChars() {
        List<TrainingSuggestionDTO.CharSuggestionItem> items = new ArrayList<>();
        items.add(new TrainingSuggestionDTO.CharSuggestionItem(null, 1, 50.0, "lower"));
        items.add(new TrainingSuggestionDTO.CharSuggestionItem("  ", 1, 50.0, "lower"));
        for (int i = 0; i < 12; i++) {
            items.add(new TrainingSuggestionDTO.CharSuggestionItem("c" + i, 2, 70.0, "lower"));
        }
        return items;
    }

    private TrainingSuggestionDTO suggestionWithFocusChars(
            List<TrainingSuggestionDTO.CharSuggestionItem> focusChars) {
        return TrainingSuggestionDTO.builder()
                .focusChars(focusChars)
                .summary("先练易错键位")
                .build();
    }

    private GameAdjustParam adjustParam() {
        GameAdjustParam param = new GameAdjustParam();
        param.setMonsterSpeed(new BigDecimal("1.8"));
        param.setMonsterCount(12);
        param.setAvgStringLength(4);
        param.setNormalRatio(50);
        param.setAttackRatio(20);
        param.setEvasiveRatio(15);
        param.setSmartRatio(15);
        param.setCurrentDifficulty(new BigDecimal("0.62"));
        return param;
    }
}
