package com.typinggame.game.domain.game.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.dto.game.GameAdjustParam;
import com.typinggame.dto.game.MonsterDataDTO;
import com.typinggame.dto.game.NextRoundResponseDTO;
import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.entity.GameRound;
import com.typinggame.game.domain.game.entity.GameSession;
import com.typinggame.game.domain.game.entity.MonsterAttempt;
import com.typinggame.game.domain.game.repository.GameRoundRepository;
import com.typinggame.game.domain.game.repository.GameSessionRepository;
import com.typinggame.game.domain.game.repository.MonsterAttemptRepository;
import com.typinggame.game.domain.game.repository.SystemMonsterTypeConfigRepository;
import com.typinggame.game.domain.game.service.CharacterConfigService;
import com.typinggame.game.domain.game.service.rule.DifficultyRule;
import com.typinggame.game.domain.game.service.rule.GeneticRule;
import com.typinggame.game.domain.game.service.rule.RuleConfigProvider;
import com.typinggame.game.domain.game.service.word.WordSourceContext;
import com.typinggame.game.domain.game.service.word.WordSourceSelector;
import com.typinggame.game.domain.game.service.word.WordSourceStrategy;
import com.typinggame.game.domain.model.service.DifficultyModelService;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import com.typinggame.game.domain.stats.service.CharacterStatsService;
import com.typinggame.game.domain.stats.service.KeyConfusionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 逐轮出题用例：参数计划组装、会话校验、计划幂等回放、代际演化触发条件与落库字段。
 * 词源抽取与难度积分本身由各自单测覆盖，这里只验证 NextRoundService 的编排与边界。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class NextRoundServiceImplTest {

    private static final Integer USER_ID = 7;
    private static final long SESSION_ID = 55L;

    @Mock
    private CharacterStatsService characterStatsService;
    @Mock
    private DifficultyModelService difficultyModelService;
    @Mock
    private CharacterConfigService characterConfigService;
    @Mock
    private WordSourceSelector wordSourceSelector;
    @Mock
    private WordSourceStrategy wordSourceStrategy;
    @Mock
    private SystemMonsterTypeConfigRepository monsterTypeConfigRepository;
    @Mock
    private GameSessionRepository gameSessionRepository;
    @Mock
    private GameRoundRepository gameRoundRepository;
    @Mock
    private MonsterAttemptRepository monsterAttemptRepository;
    @Mock
    private KeyConfusionService keyConfusionService;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private DifficultyRule difficultyRule;
    private GeneticRule geneticRule;
    private RuleConfigProvider ruleConfigProvider;
    private NextRoundServiceImpl service;

    @BeforeEach
    void setUp() {
        difficultyRule = new DifficultyRule();
        geneticRule = new GeneticRule();
        ruleConfigProvider = org.mockito.Mockito.mock(RuleConfigProvider.class);
        when(ruleConfigProvider.difficultyFor(USER_ID)).thenReturn(difficultyRule);
        when(ruleConfigProvider.geneticFor(USER_ID)).thenReturn(geneticRule);
        when(ruleConfigProvider.difficultyVersionFor(USER_ID)).thenReturn(3);
        when(characterConfigService.resolveCharTypes(USER_ID, GameMode.ENDLESS_ADAPT))
                .thenReturn(List.of("lower"));
        when(wordSourceSelector.select(any())).thenReturn(wordSourceStrategy);
        when(monsterTypeConfigRepository.findByIsActiveTrue()).thenReturn(List.of());
        service = new NextRoundServiceImpl(characterStatsService, difficultyModelService, characterConfigService,
                wordSourceSelector, monsterTypeConfigRepository, gameSessionRepository, gameRoundRepository,
                monsterAttemptRepository, keyConfusionService, ruleConfigProvider, objectMapper);
    }

    @Test
    void buildsPlanAndMonstersFromSelectedWordSource() {
        GameAdjustParam param = adjustParam(100, 0, 0, 3, 5);
        when(characterStatsService.getWeakChars(USER_ID, 10)).thenReturn(List.of(
                stats("q"), stats("  "), stats(null)));
        when(difficultyModelService.project(eq(USER_ID), eq(GameMode.ENDLESS_ADAPT), eq(2), isNull()))
                .thenReturn(param);
        when(wordSourceStrategy.generateWords(any(WordSourceContext.class)))
                .thenReturn(List.of("abc", "de", "f"));

        NextRoundResponseDTO response = service.getNextRound(USER_ID, 2, "endless",
                List.of(1, 2), List.of(3));

        ArgumentCaptor<WordSourceContext> contextCaptor = ArgumentCaptor.forClass(WordSourceContext.class);
        verify(wordSourceStrategy).generateWords(contextCaptor.capture());
        WordSourceContext context = contextCaptor.getValue();
        assertThat(context.getUserId()).isEqualTo(USER_ID);
        assertThat(context.getGameMode()).isEqualTo(GameMode.ENDLESS_ADAPT);
        assertThat(context.getCount()).isEqualTo(3);
        assertThat(context.getLength()).isEqualTo(5);
        assertThat(context.getFocusChars()).containsExactly("q");
        assertThat(context.getCharTypes()).containsExactly("lower");
        assertThat(context.getCustomDictIds()).containsExactly(1, 2);
        assertThat(context.getSystemDictIds()).containsExactly(3);

        assertThat(response.getPlanVersion()).isPositive();
        assertThat(response.getTargetAccuracy()).isEqualByComparingTo("0.85");
        assertThat(response.getAdjustParam()).isSameAs(param);
        assertThat(response.getMonsters()).hasSize(3);

        MonsterDataDTO first = response.getMonsters().get(0);
        assertThat(first.getMonsterType()).isEqualTo("NORMAL");
        assertThat(first.getTargetStr()).isEqualTo("abc");
        assertThat(first.getSpeed()).isEqualByComparingTo("1.2");
        assertThat(first.getSurvivalTime()).isZero();
        assertThat(first.getDestroyCostTime()).isZero();
        assertThat(first.getTotalCount()).isEqualTo(3);
        assertThat(first.getInputErrorCount()).isZero();
        assertThat(first.getIsTrueMean()).isEqualTo(1);
        assertThat(first.getScore()).isEqualTo(12);
        assertThat(first.getDifficultyLevel()).isEqualTo(2);
        assertThat(first.getSpawnWave()).isEqualTo(2);
        assertThat(first.getIsParent()).isFalse();
        assertThat(first.getMonsterKey()).isEqualTo("round-2-monster-0");
        assertThat(response.getMonsters().get(1).getTotalCount()).isEqualTo(2);
        verifyNoInteractions(gameSessionRepository, gameRoundRepository, monsterAttemptRepository);
    }

    @Test
    void rejectsSessionThatDoesNotBelongToUser() {
        when(gameSessionRepository.findBySessionIdAndUserId(SESSION_ID, USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getNextRound(USER_ID, SESSION_ID, 1, "endless", null, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("游戏会话不存在或无权访问");
        verifyNoInteractions(wordSourceSelector, difficultyModelService);
    }

    @Test
    void persistsNewRoundPlanWithVersionAndPayload() throws Exception {
        stubSessionAndBasePlan(null);
        when(gameRoundRepository.findBySessionIdAndRoundNum(SESSION_ID, 1)).thenReturn(Optional.empty());

        NextRoundResponseDTO response = service.getNextRound(USER_ID, SESSION_ID, 1, "endless", null, null);

        ArgumentCaptor<GameRound> roundCaptor = ArgumentCaptor.forClass(GameRound.class);
        verify(gameRoundRepository).save(roundCaptor.capture());
        GameRound round = roundCaptor.getValue();
        assertThat(round.getSessionId()).isEqualTo(SESSION_ID);
        assertThat(round.getRoundNum()).isEqualTo(1);
        assertThat(round.getPlanVersion()).isEqualTo(response.getPlanVersion());
        assertThat(round.getFormulaVersion()).isEqualTo("difficulty-v3");
        assertThat(round.getDifficultyBefore()).isEqualByComparingTo("0.40");
        assertThat(round.getTargetAccuracy()).isEqualByComparingTo("0.85");
        assertThat(round.getMonsterSpeed()).isEqualByComparingTo("1.2");
        assertThat(round.getMonsterCount()).isEqualTo(3);
        assertThat(round.getStringLength()).isEqualTo(5);
        assertThat(round.getNormalRatio()).isEqualTo(100);
        assertThat(round.getAttackerRatio()).isZero();
        assertThat(round.getEvasiveRatio()).isZero();
        assertThat(round.getSmartRatio()).isZero();
        assertThat(round.getStatus()).isEqualTo("CREATED");
        assertThat(round.getCreatedAt()).isNotNull();
        List<MonsterDataDTO> payload = objectMapper.readValue(round.getPlanPayload(),
                new TypeReference<List<MonsterDataDTO>>() {
                });
        assertThat(payload).hasSize(3);
        assertThat(payload.get(0).getTargetStr()).isEqualTo("abc");
    }

    @Test
    void replaysPersistedPlanForSameRound() throws Exception {
        stubSessionAndBasePlan(null);
        GameRound existing = new GameRound();
        existing.setRoundId(9L);
        existing.setSessionId(SESSION_ID);
        existing.setRoundNum(1);
        existing.setPlanVersion(42L);
        MonsterDataDTO persisted = new MonsterDataDTO();
        persisted.setTargetStr("zzz");
        existing.setPlanPayload(objectMapper.writeValueAsString(List.of(persisted)));
        when(gameRoundRepository.findBySessionIdAndRoundNum(SESSION_ID, 1)).thenReturn(Optional.of(existing));

        NextRoundResponseDTO response = service.getNextRound(USER_ID, SESSION_ID, 1, "endless", null, null);

        assertThat(response.getPlanVersion()).isEqualTo(42L);
        assertThat(response.getMonsters()).hasSize(1);
        assertThat(response.getMonsters().get(0).getTargetStr()).isEqualTo("zzz");
        verify(gameRoundRepository, never()).save(any(GameRound.class));
    }

    @Test
    void regeneratesPlanWhenPersistedPayloadIsCorrupt() throws Exception {
        stubSessionAndBasePlan(null);
        GameRound existing = new GameRound();
        existing.setRoundId(9L);
        existing.setPlanVersion(42L);
        existing.setPlanPayload("not-json");
        when(gameRoundRepository.findBySessionIdAndRoundNum(SESSION_ID, 1)).thenReturn(Optional.of(existing));

        NextRoundResponseDTO response = service.getNextRound(USER_ID, SESSION_ID, 1, "endless", null, null);

        assertThat(response.getPlanVersion()).isNotEqualTo(42L);
        assertThat(response.getMonsters()).hasSize(3);
        verify(gameRoundRepository).save(existing);
        assertThat(response.getPlanVersion()).isEqualTo(existing.getPlanVersion());
        assertThat(objectMapper.readValue(existing.getPlanPayload(),
                new TypeReference<List<MonsterDataDTO>>() {
                })).hasSize(3);
    }

    @Test
    void feedsPreviousRoundDifficultyIntoProjection() {
        when(gameSessionRepository.findBySessionIdAndUserId(SESSION_ID, USER_ID))
                .thenReturn(Optional.of(new GameSession()));
        GameRound previous = new GameRound();
        previous.setDifficultyAfter(new BigDecimal("0.55"));
        when(gameRoundRepository.findBySessionIdAndRoundNum(SESSION_ID, 2)).thenReturn(Optional.of(previous));
        when(gameRoundRepository.findBySessionIdAndRoundNum(SESSION_ID, 3)).thenReturn(Optional.empty());
        when(characterStatsService.getWeakChars(USER_ID, 10)).thenReturn(List.of());
        when(difficultyModelService.project(USER_ID, GameMode.ENDLESS_ADAPT, 3, 0.55))
                .thenReturn(adjustParam(100, 0, 0, 1, 5));
        when(wordSourceStrategy.generateWords(any(WordSourceContext.class))).thenReturn(List.of("abc"));
        when(monsterAttemptRepository.findBySessionIdAndResultOrderByFitnessDesc(SESSION_ID, "KILLED"))
                .thenReturn(List.of());

        service.getNextRound(USER_ID, SESSION_ID, 3, "endless", null, null);

        verify(difficultyModelService).project(USER_ID, GameMode.ENDLESS_ADAPT, 3, 0.55);
        verify(keyConfusionService, never()).getConfusionMap(any(), anyInt(), anyInt());
    }

    @Test
    void appliesInRoundGeneticWhenKilledParentsExist() {
        when(gameSessionRepository.findBySessionIdAndUserId(SESSION_ID, USER_ID))
                .thenReturn(Optional.of(new GameSession()));
        when(gameRoundRepository.findBySessionIdAndRoundNum(SESSION_ID, 3)).thenReturn(Optional.empty());
        when(characterStatsService.getWeakChars(USER_ID, 10)).thenReturn(List.of());
        when(difficultyModelService.project(USER_ID, GameMode.ENDLESS_ADAPT, 3, null))
                .thenReturn(adjustParam(100, 0, 0, 3, 5));
        when(wordSourceStrategy.generateWords(any(WordSourceContext.class)))
                .thenReturn(List.of("abc", "def", "ghi"));
        when(monsterAttemptRepository.findBySessionIdAndResultOrderByFitnessDesc(SESSION_ID, "KILLED"))
                .thenReturn(List.of(attempt(1L, "abcdef", 0.9), attempt(2L, "ghijkl", 0.8)));
        when(keyConfusionService.getConfusionMap(USER_ID, 20, 3))
                .thenReturn(Map.of("a", List.of("s")));

        NextRoundResponseDTO response = service.getNextRound(USER_ID, SESSION_ID, 3, "endless", null, null);

        assertThat(response.getMonsters()).hasSize(3);
        assertThat(response.getMonsters()).allSatisfy(monster -> {
            assertThat(monster.getParentAttemptAId()).isNotNull();
            assertThat(monster.getParentAttemptBId()).isNotNull();
            assertThat(monster.getGeneration()).isEqualTo(1);
            assertThat(monster.getMutationRate()).isEqualByComparingTo("0.15");
            assertThat(monster.getCrossoverPoint()).isPositive();
            assertThat(monster.getTargetStr()).isNotBlank();
            assertThat(monster.getTotalCount()).isEqualTo(monster.getTargetStr().length());
            assertThat(monster.getMonsterKey()).startsWith("round-3-monster-");
        });
        verify(gameRoundRepository).save(any(GameRound.class));
    }

    @Test
    void skipsGeneticWhenNoKilledParents() {
        when(gameSessionRepository.findBySessionIdAndUserId(SESSION_ID, USER_ID))
                .thenReturn(Optional.of(new GameSession()));
        when(gameRoundRepository.findBySessionIdAndRoundNum(SESSION_ID, 3)).thenReturn(Optional.empty());
        when(characterStatsService.getWeakChars(USER_ID, 10)).thenReturn(List.of());
        when(difficultyModelService.project(USER_ID, GameMode.ENDLESS_ADAPT, 3, null))
                .thenReturn(adjustParam(100, 0, 0, 1, 5));
        when(wordSourceStrategy.generateWords(any(WordSourceContext.class))).thenReturn(List.of("abc"));
        when(monsterAttemptRepository.findBySessionIdAndResultOrderByFitnessDesc(SESSION_ID, "KILLED"))
                .thenReturn(List.of());

        NextRoundResponseDTO response = service.getNextRound(USER_ID, SESSION_ID, 3, "endless", null, null);

        assertThat(response.getMonsters()).singleElement().satisfies(monster -> {
            assertThat(monster.getGeneration()).isNull();
            assertThat(monster.getParentAttemptAId()).isNull();
        });
        verify(keyConfusionService, never()).getConfusionMap(any(), anyInt(), anyInt());
    }

    @Test
    void mapsMonsterTypeByRatioBuckets() {
        when(characterStatsService.getWeakChars(USER_ID, 10)).thenReturn(List.of());
        when(wordSourceStrategy.generateWords(any(WordSourceContext.class))).thenReturn(List.of("abc"));
        when(difficultyModelService.project(eq(USER_ID), eq(GameMode.ENDLESS_ADAPT), eq(1), isNull()))
                .thenReturn(adjustParam(100, 0, 0, 1, 3),
                        adjustParam(0, 100, 0, 1, 3),
                        adjustParam(0, 0, 100, 1, 3),
                        adjustParam(0, 0, 0, 1, 3));

        assertThat(monsterTypeOfRoundOne()).isEqualTo("NORMAL");
        assertThat(monsterTypeOfRoundOne()).isEqualTo("ATTACKER");
        assertThat(monsterTypeOfRoundOne()).isEqualTo("EVASIVE");
        assertThat(monsterTypeOfRoundOne()).isEqualTo("SMART");
    }

    @Test
    void throwsWhenPlanPayloadCannotBeSerialized() throws Exception {
        stubSessionAndBasePlan(null);
        when(gameRoundRepository.findBySessionIdAndRoundNum(SESSION_ID, 1)).thenReturn(Optional.empty());
        ObjectMapper failingMapper = org.mockito.Mockito.mock(ObjectMapper.class);
        when(failingMapper.writeValueAsString(any())).thenThrow(new JsonProcessingException("boom") {
        });
        NextRoundServiceImpl failingService = new NextRoundServiceImpl(characterStatsService, difficultyModelService,
                characterConfigService, wordSourceSelector, monsterTypeConfigRepository, gameSessionRepository,
                gameRoundRepository, monsterAttemptRepository, keyConfusionService, ruleConfigProvider, failingMapper);

        assertThatThrownBy(() -> failingService.getNextRound(USER_ID, SESSION_ID, 1, "endless", null, null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("无法保存游戏轮次计划");
    }

    private String monsterTypeOfRoundOne() {
        return service.getNextRound(USER_ID, 1, "endless", null, null).getMonsters().get(0).getMonsterType();
    }

    private void stubSessionAndBasePlan(GameAdjustParam param) {
        when(gameSessionRepository.findBySessionIdAndUserId(SESSION_ID, USER_ID))
                .thenReturn(Optional.of(new GameSession()));
        when(characterStatsService.getWeakChars(USER_ID, 10)).thenReturn(List.of());
        when(difficultyModelService.project(eq(USER_ID), eq(GameMode.ENDLESS_ADAPT), anyInt(), isNull()))
                .thenReturn(param == null ? adjustParam(100, 0, 0, 3, 5) : param);
        when(wordSourceStrategy.generateWords(any(WordSourceContext.class)))
                .thenReturn(List.of("abc", "de", "f"));
        when(monsterAttemptRepository.findBySessionIdAndResultOrderByFitnessDesc(SESSION_ID, "KILLED"))
                .thenReturn(List.of());
    }

    private GameAdjustParam adjustParam(int normal, int attack, int evasive, int count, int length) {
        GameAdjustParam param = new GameAdjustParam();
        param.setMonsterSpeed(new BigDecimal("1.2"));
        param.setMonsterCount(count);
        param.setAvgStringLength(length);
        param.setNormalRatio(normal);
        param.setAttackRatio(attack);
        param.setEvasiveRatio(evasive);
        param.setSmartRatio(100 - normal - attack - evasive);
        param.setCurrentDifficulty(new BigDecimal("0.40"));
        return param;
    }

    private CharacterStats stats(String charValue) {
        CharacterStats stats = new CharacterStats();
        stats.setCharValue(charValue);
        return stats;
    }

    private MonsterAttempt attempt(Long id, String target, double fitness) {
        MonsterAttempt attempt = new MonsterAttempt();
        attempt.setAttemptId(id);
        attempt.setTargetStr(target);
        attempt.setFitness(BigDecimal.valueOf(fitness));
        return attempt;
    }
}
