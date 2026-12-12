package com.typinggame.game.domain.game.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.dto.game.GameAdjustParam;
import com.typinggame.dto.game.MonsterDataDTO;
import com.typinggame.dto.game.NextRoundResponseDTO;
import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.entity.GameRound;
import com.typinggame.game.domain.game.entity.MonsterAttempt;
import com.typinggame.game.domain.game.entity.SystemMonsterTypeConfig;
import com.typinggame.game.domain.game.repository.GameRoundRepository;
import com.typinggame.game.domain.game.repository.GameSessionRepository;
import com.typinggame.game.domain.game.repository.MonsterAttemptRepository;
import com.typinggame.game.domain.game.repository.SystemMonsterTypeConfigRepository;
import com.typinggame.game.domain.game.service.CharacterConfigService;
import com.typinggame.game.domain.game.service.NextRoundService;
import com.typinggame.game.domain.game.service.rule.GeneticEngine;
import com.typinggame.game.domain.game.service.rule.GeneticRule;
import com.typinggame.game.domain.game.service.rule.RuleConfigProvider;
import com.typinggame.game.domain.game.service.word.WordSourceContext;
import com.typinggame.game.domain.game.service.word.WordSourceSelector;
import com.typinggame.game.domain.model.service.DifficultyModelService;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import com.typinggame.game.domain.stats.service.CharacterStatsService;
import com.typinggame.game.domain.stats.service.KeyConfusionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * 逐轮出题用例实现：计划载荷按轮次幂等落库（同轮重入直接回放），
 * 无尽自适应模式在给定会话内基于上轮击杀样本做代际演化。
 */
@Service
public class NextRoundServiceImpl implements NextRoundService {

    private static final AtomicLong PLAN_SEQUENCE = new AtomicLong(0);
    /** 定向变异：最多取多少个易错字符 */
    private static final int CONFUSION_EXPECTED_LIMIT = 20;
    /** 定向变异：每个易错字符最多带几个常打错的替代字符 */
    private static final int CONFUSION_TYPED_LIMIT = 3;

    private final CharacterStatsService characterStatsService;
    private final DifficultyModelService difficultyModelService;
    private final CharacterConfigService characterConfigService;
    private final WordSourceSelector wordSourceSelector;
    private final SystemMonsterTypeConfigRepository monsterTypeConfigRepository;
    private final GameSessionRepository gameSessionRepository;
    private final GameRoundRepository gameRoundRepository;
    private final MonsterAttemptRepository monsterAttemptRepository;
    private final KeyConfusionService keyConfusionService;
    private final RuleConfigProvider ruleConfigProvider;
    private final ObjectMapper objectMapper;

    public NextRoundServiceImpl(CharacterStatsService characterStatsService,
                                DifficultyModelService difficultyModelService,
                                CharacterConfigService characterConfigService,
                                WordSourceSelector wordSourceSelector,
                                SystemMonsterTypeConfigRepository monsterTypeConfigRepository,
                                GameSessionRepository gameSessionRepository,
                                GameRoundRepository gameRoundRepository,
                                MonsterAttemptRepository monsterAttemptRepository,
                                KeyConfusionService keyConfusionService,
                                RuleConfigProvider ruleConfigProvider,
                                ObjectMapper objectMapper) {
        this.characterStatsService = characterStatsService;
        this.difficultyModelService = difficultyModelService;
        this.characterConfigService = characterConfigService;
        this.wordSourceSelector = wordSourceSelector;
        this.monsterTypeConfigRepository = monsterTypeConfigRepository;
        this.gameSessionRepository = gameSessionRepository;
        this.gameRoundRepository = gameRoundRepository;
        this.monsterAttemptRepository = monsterAttemptRepository;
        this.keyConfusionService = keyConfusionService;
        this.ruleConfigProvider = ruleConfigProvider;
        this.objectMapper = objectMapper;
    }

    @Override
    public NextRoundResponseDTO getNextRound(Integer userId, int roundNum, String gameMode,
                                             List<Integer> customDictIds, List<Integer> systemDictIds) {
        return getNextRound(userId, null, roundNum, gameMode, customDictIds, systemDictIds);
    }

    @Override
    @Transactional
    public NextRoundResponseDTO getNextRound(Integer userId, Long sessionId, int roundNum, String gameMode,
                                             List<Integer> customDictIds, List<Integer> systemDictIds) {
        GameMode mode = GameMode.fromClientMode(gameMode);
        if (sessionId != null) {
            gameSessionRepository.findBySessionIdAndUserId(sessionId, userId)
                    .orElseThrow(() -> new IllegalArgumentException("游戏会话不存在或无权访问"));
        }
        List<CharacterStats> weakChars = characterStatsService.getWeakChars(userId, 10);
        List<String> focusChars = weakChars.stream()
                .map(CharacterStats::getCharValue)
                .filter(s -> s != null && !s.isBlank())
                .collect(Collectors.toList());
        Double settledDifficulty = null;
        if (sessionId != null && roundNum > 1) {
            GameRound previous = gameRoundRepository.findBySessionIdAndRoundNum(sessionId, roundNum - 1).orElse(null);
            if (previous != null && previous.getDifficultyAfter() != null) {
                settledDifficulty = previous.getDifficultyAfter().doubleValue();
            }
        }
        GameAdjustParam adjustParam = difficultyModelService.project(userId, mode, roundNum, settledDifficulty);
        List<String> words = wordSourceSelector.select(mode).generateWords(new WordSourceContext(
                userId,
                mode,
                adjustParam.getMonsterCount(),
                adjustParam.getAvgStringLength(),
                focusChars,
                characterConfigService.resolveCharTypes(userId, mode),
                customDictIds,
                systemDictIds));
        long planVersion = PLAN_SEQUENCE.incrementAndGet();
        List<MonsterDataDTO> monsters = buildMonsters(words, adjustParam, Math.max(1, roundNum));
        if (sessionId != null && mode == GameMode.ENDLESS_ADAPT && roundNum > 1) {
            List<MonsterAttempt> parents = monsterAttemptRepository
                    .findBySessionIdAndResultOrderByFitnessDesc(sessionId, "KILLED");
            if (!parents.isEmpty()) {
                Map<String, List<String>> confusion = keyConfusionService
                        .getConfusionMap(userId, CONFUSION_EXPECTED_LIMIT, CONFUSION_TYPED_LIMIT);
                monsters = buildGeneticMonsters(monsters, parents, focusChars, confusion, roundNum, userId);
            }
        }
        NextRoundResponseDTO response = NextRoundResponseDTO.builder()
                .planVersion(planVersion)
                .targetAccuracy(BigDecimal.valueOf(ruleConfigProvider.difficultyFor(userId).getTargetAccuracy()))
                .adjustParam(adjustParam)
                .monsters(monsters)
                .build();
        if (sessionId != null) {
            GameRound round = gameRoundRepository.findBySessionIdAndRoundNum(sessionId, roundNum).orElseGet(GameRound::new);
            if (round.getRoundId() != null && round.getPlanPayload() != null && !round.getPlanPayload().isBlank()) {
                try {
                    response.setPlanVersion(round.getPlanVersion());
                    response.setMonsters(objectMapper.readValue(round.getPlanPayload(),
                            new TypeReference<List<MonsterDataDTO>>() {
                            }));
                    return response;
                } catch (JsonProcessingException ignored) {
                    // 历史载荷损坏时重新生成并覆盖，保证同一轮次仍可继续出题；
                    // 回填新计划版本，避免响应携带上面已经读出的旧版本号
                    response.setPlanVersion(planVersion);
                }
            }
            round.setSessionId(sessionId);
            round.setRoundNum(roundNum);
            round.setPlanVersion(planVersion);
            round.setFormulaVersion("difficulty-v" + ruleConfigProvider.difficultyVersionFor(userId));
            round.setDifficultyBefore(adjustParam.getCurrentDifficulty());
            round.setTargetAccuracy(response.getTargetAccuracy());
            round.setMonsterSpeed(adjustParam.getMonsterSpeed());
            round.setMonsterCount(adjustParam.getMonsterCount());
            round.setStringLength(adjustParam.getAvgStringLength());
            round.setNormalRatio(adjustParam.getNormalRatio());
            round.setAttackerRatio(adjustParam.getAttackRatio());
            round.setEvasiveRatio(adjustParam.getEvasiveRatio());
            round.setSmartRatio(adjustParam.getSmartRatio());
            try {
                round.setPlanPayload(objectMapper.writeValueAsString(response.getMonsters()));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException("无法保存游戏轮次计划", e);
            }
            round.setStatus("CREATED");
            round.setCreatedAt(new Date());
            gameRoundRepository.save(round);
        }
        return response;
    }

    private List<MonsterDataDTO> buildMonsters(List<String> words, GameAdjustParam adjustParam, int roundNum) {
        Map<String, SystemMonsterTypeConfig> configs = monsterTypeConfigRepository.findByIsActiveTrue().stream()
                .collect(Collectors.toMap(SystemMonsterTypeConfig::getType, c -> c, (a, b) -> a, LinkedHashMap::new));
        List<MonsterDataDTO> monsters = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            String type = pickMonsterType(i, adjustParam);
            SystemMonsterTypeConfig typeConfig = configs.get(type);
            MonsterDataDTO monster = new MonsterDataDTO();
            monster.setMonsterType(type);
            monster.setTargetStr(words.get(i));
            monster.setSpeed(adjustParam.getMonsterSpeed());
            monster.setSurvivalTime(0);
            monster.setDestroyCostTime(0);
            monster.setTotalCount(words.get(i).length());
            monster.setInputErrorCount(0);
            monster.setIsTrueMean(1);
            monster.setScore(resolveScore(typeConfig, roundNum));
            monster.setDifficultyLevel(roundNum);
            monster.setSpawnWave(roundNum);
            monster.setIsParent(false);
            monster.setMonsterKey("round-" + roundNum + "-monster-" + i);
            monsters.add(monster);
        }
        return monsters;
    }

    private List<MonsterDataDTO> buildGeneticMonsters(List<MonsterDataDTO> baseMonsters,
                                                      List<MonsterAttempt> attempts,
                                                      List<String> focusChars,
                                                      Map<String, List<String>> confusion,
                                                      int roundNum,
                                                      Integer userId) {
        GeneticRule genetic = ruleConfigProvider.geneticFor(userId);
        List<MonsterAttempt> ranked = attempts.stream()
                .filter(attempt -> attempt.getTargetStr() != null && !attempt.getTargetStr().isBlank())
                .sorted(Comparator.comparingDouble((MonsterAttempt attempt) ->
                        attempt.getFitness() == null ? 0d : attempt.getFitness().doubleValue()).reversed())
                .collect(Collectors.toList());
        List<MonsterAttempt> parents = GeneticEngine.limitParents(ranked, genetic.getInRoundParentLimit());
        if (parents.isEmpty()) {
            return baseMonsters;
        }
        Random random = new Random(Objects.hash("in-round-genetic", roundNum,
                parents.stream().map(MonsterAttempt::getAttemptId).toList()));
        for (int i = 0; i < baseMonsters.size(); i++) {
            MonsterDataDTO child = baseMonsters.get(i);
            MonsterAttempt parentA = GeneticEngine.tournamentPick(parents,
                    attempt -> attempt.getFitness() == null ? 0d : attempt.getFitness().doubleValue(),
                    genetic.getTournamentSize(), random);
            MonsterAttempt parentB = parents.size() > 1
                    ? GeneticEngine.tournamentPick(parents,
                    attempt -> attempt.getFitness() == null ? 0d : attempt.getFitness().doubleValue(),
                    genetic.getTournamentSize(), random)
                    : null;
            if (parentA == null) {
                continue;
            }
            if (parentB != null && Objects.equals(parentA.getAttemptId(), parentB.getAttemptId())) {
                parentB = parents.get((parents.indexOf(parentA) + 1) % parents.size());
            }
            int targetLength = Math.max(1, child.getTargetStr() == null ? 1 : child.getTargetStr().length());
            String parentBText = parentB == null ? parentA.getTargetStr() : parentB.getTargetStr();
            String crossed = GeneticEngine.crossover(parentA.getTargetStr(), parentBText, targetLength,
                    genetic.getCrossover(), random);
            int crossoverPoint = Math.min(targetLength, parentA.getTargetStr().length());
            GeneticEngine.Mutation mutation = GeneticEngine.mutate(crossed, focusChars, confusion,
                    genetic.getInRoundMutationRate(), random);
            String text = mutation.text();
            BigDecimal mutationRate = BigDecimal.valueOf(genetic.getInRoundMutationRate());
            List<Integer> mutationPositions = new ArrayList<>(mutation.positions());
            List<String> mutationChars = new ArrayList<>(mutation.chars());
            child.setTargetStr(text);
            child.setTotalCount(text.length());
            child.setMonsterKey("round-" + roundNum + "-monster-" + i);
            child.setGeneration(Math.max(parentA.getGeneration() == null ? 0 : parentA.getGeneration(),
                    parentB == null || parentB.getGeneration() == null ? 0 : parentB.getGeneration()) + 1);
            child.setParentAttemptAId(parentA.getAttemptId());
            child.setParentAttemptBId(parentB == null ? null : parentB.getAttemptId());
            child.setCrossoverPoint(crossoverPoint);
            child.setMutationRate(mutationRate);
            child.setMutationPositions(mutationPositions.stream().map(String::valueOf).collect(Collectors.joining(",")));
            child.setMutationChars(String.join("", mutationChars));
        }
        return baseMonsters;
    }

    private String pickMonsterType(int index, GameAdjustParam adjustParam) {
        int bucket = ThreadLocalRandom.current().nextInt(100);
        if (bucket < adjustParam.getNormalRatio()) {
            return "NORMAL";
        }
        if (bucket < adjustParam.getNormalRatio() + adjustParam.getAttackRatio()) {
            return "ATTACKER";
        }
        if (bucket < adjustParam.getNormalRatio() + adjustParam.getAttackRatio() + adjustParam.getEvasiveRatio()) {
            return "EVASIVE";
        }
        return "SMART";
    }

    private Integer resolveScore(SystemMonsterTypeConfig typeConfig, int roundNum) {
        Integer baseScore = typeConfig == null || typeConfig.getScore() == null ? 10 : typeConfig.getScore();
        return baseScore + Math.max(0, roundNum - 1) * 2;
    }
}
