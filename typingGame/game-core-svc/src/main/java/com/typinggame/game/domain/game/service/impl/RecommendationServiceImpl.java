package com.typinggame.game.domain.game.service.impl;

import com.typinggame.dto.game.GameAdjustParam;
import com.typinggame.dto.game.GameRecommendDTO;
import com.typinggame.dto.stats.TrainingSuggestionDTO;
import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.service.CharacterConfigService;
import com.typinggame.game.domain.game.service.RecommendationService;
import com.typinggame.game.domain.game.service.word.WordSourceContext;
import com.typinggame.game.domain.game.service.word.WordSourceSelector;
import com.typinggame.game.domain.model.service.DifficultyModelService;
import com.typinggame.game.domain.stats.service.StatsService;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 赛前推荐用例实现：只做聚合编排，难度与词源分别委托对应领域服务。
 */
@Service
public class RecommendationServiceImpl implements RecommendationService {

    private final StatsService statsService;
    private final DifficultyModelService difficultyModelService;
    private final CharacterConfigService characterConfigService;
    private final WordSourceSelector wordSourceSelector;

    public RecommendationServiceImpl(StatsService statsService,
                                     DifficultyModelService difficultyModelService,
                                     CharacterConfigService characterConfigService,
                                     WordSourceSelector wordSourceSelector) {
        this.statsService = statsService;
        this.difficultyModelService = difficultyModelService;
        this.characterConfigService = characterConfigService;
        this.wordSourceSelector = wordSourceSelector;
    }

    @Override
    public GameRecommendDTO getRecommend(Integer userId, String gameMode) {
        GameMode mode = GameMode.fromClientMode(gameMode);
        TrainingSuggestionDTO suggestion = statsService.getTrainingSuggestions(userId);
        List<String> focusChars = extractFocusChars(suggestion);
        // 统计侧可能因无历史返回 null；推荐仍需可用，故摘要按缺失处理而不是直接解引用
        String summary = suggestion == null ? null : suggestion.getSummary();
        GameAdjustParam adjustParam = difficultyModelService.project(userId, mode, 1, null);
        List<String> words = wordSourceSelector.select(mode).generateWords(new WordSourceContext(
                userId, mode, 8, 3, focusChars, characterConfigService.resolveCharTypes(userId, mode), null, null));

        return GameRecommendDTO.builder()
                .focusChars(focusChars)
                .suggestedBaseSpeed(adjustParam.getMonsterSpeed().doubleValue())
                .suggestedMode(mode.toClientMode())
                .previewWords(words)
                .summary(summary)
                .suggestedMonsterCount(adjustParam.getMonsterCount())
                .suggestedAvgStringLength(adjustParam.getAvgStringLength())
                .suggestedNormalRatio(adjustParam.getNormalRatio())
                .suggestedAttackRatio(adjustParam.getAttackRatio())
                .suggestedEvasiveRatio(adjustParam.getEvasiveRatio())
                .suggestedSmartRatio(adjustParam.getSmartRatio())
                .currentDifficulty(adjustParam.getCurrentDifficulty())
                .build();
    }

    private List<String> extractFocusChars(TrainingSuggestionDTO suggestion) {
        if (suggestion == null || suggestion.getFocusChars() == null) {
            return Collections.emptyList();
        }
        return suggestion.getFocusChars().stream()
                .map(TrainingSuggestionDTO.CharSuggestionItem::getCharacter)
                .filter(s -> s != null && !s.isBlank())
                .limit(10)
                .collect(Collectors.toList());
    }
}
