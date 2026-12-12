package com.typinggame.game.domain.record.service.impl;

import com.typinggame.dto.dictionary.DictionaryPracticeUpdateDTO;
import com.typinggame.dto.game.GameRecordUploadDTO;
import com.typinggame.dto.user.DailyStatsUpdateDTO;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.game.entity.MonsterData;
import com.typinggame.game.domain.game.entity.StringParent;
import com.typinggame.game.domain.model.entity.ModelInitParams;
import com.typinggame.game.domain.model.entity.UserModelAdaptLog;
import com.typinggame.game.domain.model.entity.UserModelParams;
import com.typinggame.game.domain.model.service.UserModelService;
import com.typinggame.game.domain.game.service.GameRoundQueryService;
import com.typinggame.game.domain.game.service.MonsterDataService;
import com.typinggame.game.domain.game.service.StringParentService;
import com.typinggame.game.domain.game.service.rule.DifficultyEngine;
import com.typinggame.game.domain.game.service.rule.DifficultyRule;
import com.typinggame.game.domain.game.service.rule.GeneticRule;
import com.typinggame.game.domain.game.service.rule.RuleConfigProvider;
import com.typinggame.game.domain.record.service.GameRecordPostProcessService;
import com.typinggame.game.support.client.UserProfileClient;
import com.typinggame.game.support.client.DictionaryPracticeClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 领域服务实现：承接 Controller/用例编排。
 */
@Service
public class GameRecordPostProcessServiceImpl implements GameRecordPostProcessService {

    private final UserProfileClient userProfileClient;
    private final UserModelService userModelService;
    private final StringParentService stringParentService;
    private final MonsterDataService monsterDataService;
    private final DictionaryPracticeClient dictionaryPracticeClient;
    private final GameRoundQueryService gameRoundQueryService;
    private final RuleConfigProvider ruleConfigProvider;

    public GameRecordPostProcessServiceImpl(UserProfileClient userProfileClient,
                                             UserModelService userModelService,
                                             StringParentService stringParentService,
                                             MonsterDataService monsterDataService,
                                             DictionaryPracticeClient dictionaryPracticeClient,
                                             GameRoundQueryService gameRoundQueryService,
                                             RuleConfigProvider ruleConfigProvider) {
        this.userProfileClient = userProfileClient;
        this.userModelService = userModelService;
        this.stringParentService = stringParentService;
        this.monsterDataService = monsterDataService;
        this.dictionaryPracticeClient = dictionaryPracticeClient;
        this.gameRoundQueryService = gameRoundQueryService;
        this.ruleConfigProvider = ruleConfigProvider;
    }

    @Override
    @Transactional
    public BigDecimal process(Integer userId, GameRecord record, GameRecordUploadDTO uploadDTO, List<MonsterData> monsters) {
        upsertDailyStats(userId, record);
        BigDecimal currentDifficulty = updateUserModelAndLog(userId, record);
        updateStringParents(userId, monsters);
        updateDictionaryWordStats(uploadDTO, monsters);
        return currentDifficulty;
    }

    private void upsertDailyStats(Integer userId, GameRecord record) {
        DailyStatsUpdateDTO update = new DailyStatsUpdateDTO();
        update.setStatDate(record.getCreateTime() == null
                ? LocalDate.now()
                : record.getCreateTime().toInstant().atZone(ZoneId.systemDefault()).toLocalDate());
        update.setGameMode(record.getGameMode());
        update.setTotalScore(safeInt(record.getTotalScore()));
        update.setTotalChars(safeInt(record.getTotalChars()));
        update.setCorrectChars(safeInt(record.getCorrectChars()));
        update.setAvgSpeed(record.getAvgSpeed());
        update.setAvgAccuracy(record.getAvgAccuracy());
        update.setPeakSpeed(record.getPeakSpeed());
        update.setPeakAccuracy(record.getPeakAccuracy());
        userProfileClient.upsertDailyStats(userId, update);
    }

    private BigDecimal updateUserModelAndLog(Integer userId, GameRecord record) {
        UserModelParams params = resolveUserModelParams(userId, record.getGameMode());
        BigDecimal before = params.getLastDifficulty();
        BigDecimal after = calculatePostGameDifficulty(userId, before, record);
        params.setLatestRound(record.getRoundNum());
        params.setLastDifficulty(after);
        params.setConsecutiveMismatchRound(resolveMismatchRound(params, before, after));
        params.setLastAdjustTime(new Date());
        params.setUpdateTime(new Date());
        userModelService.saveUserModelParams(params);
        writeAdaptLog(userId, record, before, after, params);
        return after;
    }

    private UserModelParams resolveUserModelParams(Integer userId, String gameMode) {
        // 首次结算并发时由 model 域用唯一键兜底并回读，避免重复插入导致 500
        return userModelService.findOrCreateUserModelParams(userId, gameMode,
                () -> buildUserModelParams(userId, gameMode));
    }

    private UserModelParams buildUserModelParams(Integer userId, String gameMode) {
        ModelInitParams init = userModelService.findInitParams(gameMode);
        Date now = new Date();
        UserModelParams params = new UserModelParams();
        params.setUserId(userId);
        params.setGameMode(gameMode);
        params.setLatestRound(0);
        params.setLastDifficulty(defaultDecimal(init.getInitDifficulty(), "0.30"));
        params.setWeightRealAccuracy(defaultDecimal(init.getWeightRealAccuracy(), "0.35"));
        params.setWeightRealSpeed(defaultDecimal(init.getWeightRealSpeed(), "0.25"));
        params.setWeightCharErrorRate(defaultDecimal(init.getWeightCharErrorRate(), "0.20"));
        params.setWeightHistoryAccuracy(defaultDecimal(init.getWeightHistoryAccuracy(), "0.10"));
        params.setWeightHistoryPeakSpeed(defaultDecimal(init.getWeightHistoryPeakSpeed(), "0.05"));
        params.setWeightErrorCharRatio(defaultDecimal(init.getWeightErrorCharRatio(), "0.05"));
        params.setWeightCurrentRound(defaultDecimal(init.getWeightCurrentRound(), "0.10"));
        params.setFatigueBufferFlag(Boolean.FALSE);
        params.setProgressSpeedFlag(Boolean.FALSE);
        params.setRollbackFlag(Boolean.FALSE);
        params.setMaxAdjustRatio(defaultDecimal(init.getMaxAdjustRatio(), "0.30"));
        params.setSmoothAdjustCoeff(defaultDecimal(init.getSmoothAdjustCoeff(), "0.80"));
        GeneticRule genetic = ruleConfigProvider.geneticFor(userId);
        params.setCrossoverRate(BigDecimal.ONE);
        params.setMutationRate(BigDecimal.valueOf(genetic.getCrossRoundMutationRate()));
        params.setSpeedAdjustCoeff(BigDecimal.ONE);
        params.setLengthAdjustCoeff(BigDecimal.ONE);
        params.setConsecutiveMismatchRound(0);
        params.setCreateTime(now);
        params.setUpdateTime(now);
        return params;
    }

    private BigDecimal calculatePostGameDifficulty(Integer userId, BigDecimal before, GameRecord record) {
        if (record.getLastRoundId() != null) {
            BigDecimal settled = gameRoundQueryService.findDifficultyAfter(record.getLastRoundId());
            if (settled != null) {
                return settled.setScale(4, RoundingMode.HALF_UP);
            }
        }
        DifficultyRule rule = ruleConfigProvider.difficultyFor(userId);
        double base = before == null ? rule.getInitialDifficulty() : before.doubleValue();
        // 避免三元表达式混用 double/Double 触发隐式拆箱：两个准确率字段都为空时不应抛 NPE
        Double accuracy = null;
        if (record.getAccuracyRatio() != null) {
            accuracy = record.getAccuracyRatio().doubleValue();
        } else if (record.getAvgAccuracy() != null) {
            accuracy = record.getAvgAccuracy().doubleValue();
        }
        double next = DifficultyEngine.nextDifficulty(rule, base, accuracy, null, Math.max(1, safeInt(record.getRoundNum())), 0, safeInt(record.getTotalChars()));
        return BigDecimal.valueOf(next).setScale(4, RoundingMode.HALF_UP);
    }

    private int resolveMismatchRound(UserModelParams params, BigDecimal before, BigDecimal after) {
        if (before == null || after == null || before.compareTo(after) == 0) {
            return 0;
        }
        return safeInt(params.getConsecutiveMismatchRound()) + 1;
    }

    private void writeAdaptLog(Integer userId, GameRecord record, BigDecimal before, BigDecimal after, UserModelParams params) {
        DifficultyRule rule = ruleConfigProvider.difficultyFor(userId);
        int monsterCount = DifficultyEngine.monsterCount(rule, after == null ? rule.getInitialDifficulty() : after.doubleValue(),
                Math.max(1, safeInt(record.getRoundNum())));
        UserModelAdaptLog log = new UserModelAdaptLog();
        log.setUserId(userId);
        log.setGameRecordId(record.getRecordId());
        log.setGameMode(record.getGameMode());
        log.setRoundNum(record.getRoundNum());
        log.setBeforeDifficulty(scale4(before));
        log.setAfterDifficulty(scale4(after));
        log.setTriggerRule("SESSION_SUMMARY");
        log.setAdjustParams("{"
                + "\"accuracy\":" + decimal(record.getAvgAccuracy())
                + ",\"speed\":" + decimal(record.getAvgSpeed())
                + ",\"weakCharCount\":0"
                + ",\"ruleVersion\":" + ruleConfigProvider.difficultyVersionFor(userId)
                + ",\"monsterCount\":" + monsterCount
                + ",\"consecutiveMismatchRound\":" + safeInt(params.getConsecutiveMismatchRound())
                + ",\"triggerHint\":\"" + resolveTriggerHint(record.getAvgAccuracy(), rule) + "\""
                + "}");
        log.setLogTime(LocalDateTime.now());
        userModelService.saveAdaptLog(log);
    }

    static String resolveTriggerHint(BigDecimal accuracy, DifficultyRule rule) {
        if (accuracy == null) return "SMOOTH_ROUND_PROGRESS";
        double percent = accuracy.doubleValue() > 1 ? accuracy.doubleValue() : accuracy.doubleValue() * 100.0;
        if (percent >= rule.getHighAccuracyAdvanceThreshold()) return "HIGH_ACCURACY_ADVANCE";
        if (percent <= rule.getLowAccuracyRollbackThreshold()) return "LOW_ACCURACY_ROLLBACK";
        return "SMOOTH_ROUND_PROGRESS";
    }

    private BigDecimal scale4(BigDecimal value) {
        return value == null ? null : value.setScale(4, RoundingMode.HALF_UP);
    }

    private void updateStringParents(Integer userId, List<MonsterData> monsters) {
        if (monsters == null || monsters.isEmpty()) return;
        List<MonsterData> parents = monsters.stream()
                .filter(m -> m.getMonsterId() != null && m.getTargetStr() != null && !m.getTargetStr().isBlank())
                .sorted(Comparator.comparing((MonsterData m) -> safeInt(m.getScore())).reversed()
                        .thenComparing(Comparator.comparing((MonsterData m) -> safeInt(m.getSurvivalTime())).reversed())
                        .thenComparing(MonsterData::getMonsterId))
                .limit(ruleConfigProvider.geneticFor(userId).getCrossRoundParentLimit())
                .collect(Collectors.toList());
        if (parents.isEmpty()) return;
        parents.forEach(m -> m.setIsParent(true));
        monsterDataService.saveAll(parents);
        String ids = parents.stream().map(MonsterData::getMonsterId).map(String::valueOf).collect(Collectors.joining(","));
        StringParent parent = stringParentService.findByUserId(userId).orElseGet(() -> {
            StringParent created = new StringParent();
            created.setUserId(userId);
            created.setCreateTime(LocalDateTime.now());
            return created;
        });
        parent.setStrParents(ids);
        parent.setUpdateTime(LocalDateTime.now());
        stringParentService.save(parent);
    }

    private void updateDictionaryWordStats(GameRecordUploadDTO uploadDTO, List<MonsterData> monsters) {
        if (uploadDTO == null || uploadDTO.getCustomDictIds() == null || uploadDTO.getCustomDictIds().isEmpty() || monsters == null || monsters.isEmpty()) {
            return;
        }
        Map<String, List<MonsterData>> monstersByWord = monsters.stream()
                .filter(monster -> monster.getTargetStr() != null && !monster.getTargetStr().isBlank())
                .collect(Collectors.groupingBy(MonsterData::getTargetStr));
        if (monstersByWord.isEmpty()) {
            return;
        }
        List<DictionaryPracticeUpdateDTO.PracticeItem> items = new ArrayList<>(monstersByWord.size());
        monstersByWord.forEach((word, matched) -> {
            DictionaryPracticeUpdateDTO.PracticeItem item = new DictionaryPracticeUpdateDTO.PracticeItem();
            item.setWord(word);
            item.setPracticeCount(matched.size());
            item.setErrorCount(matched.stream().mapToInt(monster -> safeInt(monster.getInputErrorCount())).sum());
            items.add(item);
        });
        dictionaryPracticeClient.recordPractice(uploadDTO.getCustomDictIds(), items);
    }

    private BigDecimal defaultDecimal(BigDecimal value, String fallback) {
        return value == null ? new BigDecimal(fallback) : value;
    }

    private String decimal(BigDecimal value) {
        return value == null ? "0" : value.toPlainString();
    }

    private int safeInt(Integer value) {
        return value == null ? 0 : value;
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
