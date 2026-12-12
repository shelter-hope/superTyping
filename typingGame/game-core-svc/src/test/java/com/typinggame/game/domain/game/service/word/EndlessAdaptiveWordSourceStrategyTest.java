package com.typinggame.game.domain.game.service.word;

import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.entity.MonsterData;
import com.typinggame.game.domain.game.entity.StringParent;
import com.typinggame.game.domain.game.repository.MonsterDataRepository;
import com.typinggame.game.domain.game.repository.StringParentRepository;
import com.typinggame.game.domain.game.service.rule.DifficultyRule;
import com.typinggame.game.domain.game.service.rule.GeneticEngine;
import com.typinggame.game.domain.game.service.rule.GeneticRule;
import com.typinggame.game.domain.game.service.rule.RuleConfigProvider;
import com.typinggame.game.domain.stats.service.KeyConfusionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 无尽/限时词源：字符类型与易错字符池、父本加载与解析、跨局进化的确定性、数量与长度夹取、回退补词。
 * 随机源在跨局进化中按用户与父本定种子，因此同一输入可复现；普通池抽取只校验取值范围。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EndlessAdaptiveWordSourceStrategyTest {

    private static final Integer USER_ID = 7;

    @Mock
    private StringParentRepository stringParentRepository;
    @Mock
    private MonsterDataRepository monsterDataRepository;
    @Mock
    private RuleConfigProvider ruleConfigProvider;
    @Mock
    private KeyConfusionService keyConfusionService;

    private GeneticRule geneticRule;
    private DifficultyRule difficultyRule;
    private EndlessAdaptiveWordSourceStrategy strategy;

    @BeforeEach
    void setUp() {
        geneticRule = new GeneticRule();
        geneticRule.setCrossRoundParentLimit(10);
        geneticRule.setCrossRoundMutationRate(0.15);
        geneticRule.setCrossover(GeneticEngine.CROSSOVER_TWO_POINT);
        difficultyRule = new DifficultyRule();
        when(ruleConfigProvider.geneticFor(any())).thenReturn(geneticRule);
        when(ruleConfigProvider.difficultyFor(any())).thenReturn(difficultyRule);
        when(keyConfusionService.getConfusionMap(any(), anyInt(), anyInt())).thenReturn(Map.of());
        strategy = new EndlessAdaptiveWordSourceStrategy(stringParentRepository, monsterDataRepository,
                ruleConfigProvider, keyConfusionService);
    }

    @Test
    void supportsOnlyEndlessAndLimitModes() {
        assertThat(strategy.supports(GameMode.ENDLESS_ADAPT)).isTrue();
        assertThat(strategy.supports(GameMode.LIMIT_TIME)).isTrue();
        assertThat(strategy.supports(GameMode.WORD_SOURCE)).isFalse();
    }

    @Test
    void buildsDefaultPoolWhenCharTypesEmpty() {
        WordSourceContext context = context(GameMode.ENDLESS_ADAPT, 1, 5, List.of(), List.of());

        List<String> words = strategy.generateWords(context);

        // 数量夹取到下限 3，长度取请求值
        assertThat(words).hasSize(3);
        assertThat(words).allSatisfy(word -> assertThat(word).hasSize(5));
        verifyNoInteractions(monsterDataRepository);
    }

    @Test
    void restrictsGeneratedCharsByCharType() {
        List<String> digits = strategy.generateWords(context(GameMode.ENDLESS_ADAPT, 4, 6, List.of(), List.of("number")));
        assertThat(digits).hasSize(4);
        assertThat(digits).allSatisfy(word -> assertThat(word).matches("\\d{6}"));

        List<String> upper = strategy.generateWords(context(GameMode.ENDLESS_ADAPT, 3, 4, List.of(), List.of("upper")));
        assertThat(upper).allSatisfy(word -> assertThat(word).matches("[A-Z]{4}"));

        List<String> chinese = strategy.generateWords(context(GameMode.ENDLESS_ADAPT, 3, 3, List.of(), List.of("chinese")));
        assertThat(chinese).allSatisfy(word -> {
            assertThat(word).hasSize(3);
            assertThat(word.codePoints().allMatch(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN))
                    .isTrue();
        });
    }

    @Test
    void clampsCountAndLengthBounds() {
        List<String> maxCount = strategy.generateWords(
                context(GameMode.ENDLESS_ADAPT, 100, 100, List.of(), List.of("number")));
        assertThat(maxCount).hasSize(25);
        assertThat(maxCount).allSatisfy(word -> assertThat(word).hasSize(15));

        List<String> minBounds = strategy.generateWords(
                context(GameMode.ENDLESS_ADAPT, 0, 0, List.of(), List.of("number")));
        assertThat(minBounds).hasSize(3);
        assertThat(minBounds).allSatisfy(word -> assertThat(word).hasSize(1));
    }

    @Test
    void loadsParentStringsAndParsesIds() {
        StringParent parent = new StringParent();
        parent.setStrParents("1, x, 2");
        when(stringParentRepository.findByUserId(USER_ID)).thenReturn(Optional.of(parent));
        when(monsterDataRepository.findByMonsterIdIn(List.of(1, 2)))
                .thenReturn(List.of(monster("aaaa"), monster("bbbb"), monster("  ")));

        List<String> words = strategy.generateWords(
                context(GameMode.WORD_SOURCE, 3, 4, List.of(), List.of("number")));

        ArgumentCaptor<List<Integer>> idsCaptor = ArgumentCaptor.forClass(List.class);
        verify(monsterDataRepository).findByMonsterIdIn(idsCaptor.capture());
        assertThat(idsCaptor.getValue()).containsExactly(1, 2);
        assertThat(words).hasSize(3);
    }

    @Test
    void skipsParentLookupForAnonymousUser() {
        WordSourceContext anonymous = new WordSourceContext(null, GameMode.ENDLESS_ADAPT, 3, 2,
                List.of(), List.of("lower"), List.of(), List.of());
        List<String> words = strategy.generateWords(anonymous);

        assertThat(words).hasSize(3);
        verifyNoInteractions(stringParentRepository, monsterDataRepository);
    }

    @Test
    void skipsMonsterLookupWhenParentIdsBlank() {
        StringParent parent = new StringParent();
        parent.setStrParents("  ");
        when(stringParentRepository.findByUserId(USER_ID)).thenReturn(Optional.of(parent));

        strategy.generateWords(context(GameMode.WORD_SOURCE, 3, 2, List.of(), List.of("number")));

        verifyNoInteractions(monsterDataRepository);
    }

    @Test
    void crossRoundEvolutionIsDeterministicAndMatchesRequestedShape() {
        stubTwoParents("abcabc", "defdef");
        WordSourceContext context = context(GameMode.ENDLESS_ADAPT, 4, 6, List.of("z"), List.of("number"));

        List<String> first = strategy.generateWords(context);
        List<String> second = strategy.generateWords(context);

        assertThat(first).hasSize(4);
        assertThat(first).allSatisfy(word -> assertThat(word).hasSize(6).isNotBlank());
        assertThat(first).containsExactlyElementsOf(second);
        verify(keyConfusionService, org.mockito.Mockito.atLeastOnce())
                .getConfusionMap(eq(USER_ID), eq(20), eq(3));
    }

    @Test
    void crossRoundFallsBackToPoolWhenEvolutionOutputTooShort() {
        // 两个完全相同的父本 + 零变异率，交叉只会得到同一条唯一串，触发回退补词
        stubTwoParents("aaaa", "aaaa");
        geneticRule.setCrossRoundMutationRate(0);
        List<String> words = strategy.generateWords(
                context(GameMode.ENDLESS_ADAPT, 5, 3, List.of(), List.of("number")));

        assertThat(words).hasSize(5);
        assertThat(words).allSatisfy(word -> assertThat(word).isNotBlank());
    }

    @Test
    void singleParentDoesNotTriggerCrossRoundEvolution() {
        stubTwoParents("AAAA", null);
        List<String> words = strategy.generateWords(
                context(GameMode.ENDLESS_ADAPT, 3, 2, List.of(), List.of("upper")));

        assertThat(words).hasSize(3);
        assertThat(words).allSatisfy(word ->
                assertThat(word.chars().allMatch(Character::isUpperCase)).isTrue());
    }

    @Test
    void wordSourceModeSkipsEvolutionEvenWithParents() {
        stubTwoParents("AAAA", "BBBB");
        List<String> words = strategy.generateWords(
                context(GameMode.WORD_SOURCE, 3, 2, List.of(), List.of("upper")));

        assertThat(words).hasSize(3);
        assertThat(words).allSatisfy(word ->
                assertThat(word.chars().allMatch(Character::isUpperCase)).isTrue());
    }

    private void stubTwoParents(String first, String second) {
        StringParent parent = new StringParent();
        parent.setStrParents("1,2");
        when(stringParentRepository.findByUserId(USER_ID)).thenReturn(Optional.of(parent));
        List<MonsterData> monsters = second == null
                ? List.of(monster(first))
                : List.of(monster(first), monster(second));
        when(monsterDataRepository.findByMonsterIdIn(List.of(1, 2))).thenReturn(monsters);
    }

    private WordSourceContext context(GameMode mode, int count, int length, List<String> focusChars,
                                      List<String> charTypes) {
        return new WordSourceContext(USER_ID, mode, count, length, focusChars, charTypes, List.of(), List.of());
    }

    private MonsterData monster(String target) {
        MonsterData monster = new MonsterData();
        monster.setTargetStr(target);
        return monster;
    }
}
