package com.typinggame.game.domain.record.service.impl;

import com.typinggame.dto.dictionary.DictionaryPracticeUpdateDTO;
import com.typinggame.dto.game.GameRecordUploadDTO;
import com.typinggame.dto.user.DailyStatsUpdateDTO;
import com.typinggame.game.domain.game.entity.MonsterData;
import com.typinggame.game.domain.game.entity.StringParent;
import com.typinggame.game.domain.game.service.GameRoundQueryService;
import com.typinggame.game.domain.game.service.MonsterDataService;
import com.typinggame.game.domain.game.service.StringParentService;
import com.typinggame.game.domain.game.service.rule.DifficultyRule;
import com.typinggame.game.domain.game.service.rule.GeneticRule;
import com.typinggame.game.domain.game.service.rule.RuleConfigProvider;
import com.typinggame.game.domain.model.entity.ModelInitParams;
import com.typinggame.game.domain.model.entity.UserModelAdaptLog;
import com.typinggame.game.domain.model.entity.UserModelParams;
import com.typinggame.game.domain.model.service.UserModelService;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.support.client.DictionaryPracticeClient;
import com.typinggame.game.support.client.UserProfileClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 结算后处理的行为契约：每日统计回写、难度推进与自适应日志、父代字符串挑选、词库练习回写。
 * 难度算法本身由 DifficultyEngine 单测覆盖，这里只验证编排顺序、入参组装与边界跳过。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GameRecordPostProcessServiceImplTest {

    private static final Integer USER_ID = 7;
    private static final String MODE = "ENDLESS_ADAPT";

    @Mock
    private UserProfileClient userProfileClient;
    @Mock
    private UserModelService userModelService;
    @Mock
    private StringParentService stringParentService;
    @Mock
    private MonsterDataService monsterDataService;
    @Mock
    private DictionaryPracticeClient dictionaryPracticeClient;
    @Mock
    private GameRoundQueryService gameRoundQueryService;
    @Mock
    private RuleConfigProvider ruleConfigProvider;

    private DifficultyRule difficultyRule;
    private GeneticRule geneticRule;
    private GameRecordPostProcessServiceImpl service;

    @BeforeEach
    void setUp() {
        difficultyRule = new DifficultyRule();
        geneticRule = new GeneticRule();
        geneticRule.setCrossRoundParentLimit(2);
        when(ruleConfigProvider.difficultyFor(USER_ID)).thenReturn(difficultyRule);
        when(ruleConfigProvider.geneticFor(USER_ID)).thenReturn(geneticRule);
        when(ruleConfigProvider.difficultyVersionFor(USER_ID)).thenReturn(3);
        service = new GameRecordPostProcessServiceImpl(userProfileClient, userModelService, stringParentService,
                monsterDataService, dictionaryPracticeClient, gameRoundQueryService, ruleConfigProvider);
    }

    @Test
    void processWritesDailyStatsModelParamsAndAdaptLog() {
        GameRecord record = record(0.85);
        record.setCreateTime(new Date(1_700_000_000_000L));
        GameRecordUploadDTO upload = new GameRecordUploadDTO();
        stubModelParams(0.30, 0);

        BigDecimal difficulty = service.process(USER_ID, record, upload, List.of());

        assertThat(difficulty).isEqualByComparingTo("0.3000");

        ArgumentCaptor<DailyStatsUpdateDTO> dailyCaptor = ArgumentCaptor.forClass(DailyStatsUpdateDTO.class);
        verify(userProfileClient).upsertDailyStats(eq(USER_ID), dailyCaptor.capture());
        DailyStatsUpdateDTO daily = dailyCaptor.getValue();
        assertThat(daily.getStatDate()).isNotNull();
        assertThat(daily.getGameMode()).isEqualTo(MODE);
        assertThat(daily.getTotalScore()).isEqualTo(500);
        assertThat(daily.getTotalChars()).isEqualTo(100);
        assertThat(daily.getCorrectChars()).isEqualTo(95);
        assertThat(daily.getAvgSpeed()).isEqualByComparingTo("200.0");

        ArgumentCaptor<UserModelParams> paramsCaptor = ArgumentCaptor.forClass(UserModelParams.class);
        verify(userModelService).saveUserModelParams(paramsCaptor.capture());
        UserModelParams params = paramsCaptor.getValue();
        assertThat(params.getLatestRound()).isEqualTo(10);
        assertThat(params.getLastDifficulty()).isEqualByComparingTo("0.3000");
        assertThat(params.getConsecutiveMismatchRound()).isZero();
        assertThat(params.getLastAdjustTime()).isNotNull();

        ArgumentCaptor<UserModelAdaptLog> logCaptor = ArgumentCaptor.forClass(UserModelAdaptLog.class);
        verify(userModelService).saveAdaptLog(logCaptor.capture());
        UserModelAdaptLog adaptLog = logCaptor.getValue();
        assertThat(adaptLog.getTriggerRule()).isEqualTo("SESSION_SUMMARY");
        assertThat(adaptLog.getBeforeDifficulty()).isEqualByComparingTo("0.3000");
        assertThat(adaptLog.getAfterDifficulty()).isEqualByComparingTo("0.3000");
        assertThat(adaptLog.getAdjustParams())
                .contains("\"accuracy\":85")
                .contains("\"ruleVersion\":3")
                .contains("\"triggerHint\":\"HIGH_ACCURACY_ADVANCE\"");

        verifyNoInteractions(stringParentService, dictionaryPracticeClient, monsterDataService);
    }

    @Test
    void processUsesSettledRoundDifficultyWhenAvailable() {
        GameRecord record = record(0.60);
        record.setLastRoundId(99L);
        when(gameRoundQueryService.findDifficultyAfter(99L)).thenReturn(new BigDecimal("0.61234"));
        stubModelParams(0.50, 0);

        BigDecimal difficulty = service.process(USER_ID, record, new GameRecordUploadDTO(), List.of());

        assertThat(difficulty).isEqualByComparingTo("0.6123");
        ArgumentCaptor<UserModelParams> paramsCaptor = ArgumentCaptor.forClass(UserModelParams.class);
        verify(userModelService).saveUserModelParams(paramsCaptor.capture());
        assertThat(paramsCaptor.getValue().getLastDifficulty()).isEqualByComparingTo("0.6123");
    }

    @Test
    void processFallsBackToEngineWhenSettledDifficultyMissing() {
        GameRecord record = record(0.85);
        record.setLastRoundId(99L);
        when(gameRoundQueryService.findDifficultyAfter(99L)).thenReturn(null);
        stubModelParams(0.30, 0);

        assertThat(service.process(USER_ID, record, new GameRecordUploadDTO(), List.of()))
                .isEqualByComparingTo("0.3000");
    }

    @Test
    void processTreatsFallbackAccuracyFromAvgAccuracyWhenRatioMissing() {
        GameRecord record = record(null);
        record.setAvgAccuracy(new BigDecimal("85"));
        stubModelParams(0.30, 0);

        assertThat(service.process(USER_ID, record, new GameRecordUploadDTO(), List.of()))
                .isEqualByComparingTo("0.3000");
    }

    @Test
    void processIncrementsConsecutiveMismatchWhenDifficultyMoves() {
        GameRecord record = record(0.85);
        record.setLastRoundId(99L);
        when(gameRoundQueryService.findDifficultyAfter(99L)).thenReturn(new BigDecimal("0.42"));
        stubModelParams(0.50, 2);

        service.process(USER_ID, record, new GameRecordUploadDTO(), List.of());

        ArgumentCaptor<UserModelParams> paramsCaptor = ArgumentCaptor.forClass(UserModelParams.class);
        verify(userModelService).saveUserModelParams(paramsCaptor.capture());
        assertThat(paramsCaptor.getValue().getConsecutiveMismatchRound()).isEqualTo(3);
    }

    @Test
    void dailyStatsHandlesMissingCreateTimeAndNullFields() {
        GameRecord record = new GameRecord();
        record.setGameMode(MODE);
        record.setRoundNum(1);
        stubModelParams(0.30, 0);

        service.process(USER_ID, record, null, null);

        ArgumentCaptor<DailyStatsUpdateDTO> dailyCaptor = ArgumentCaptor.forClass(DailyStatsUpdateDTO.class);
        verify(userProfileClient).upsertDailyStats(eq(USER_ID), dailyCaptor.capture());
        DailyStatsUpdateDTO daily = dailyCaptor.getValue();
        assertThat(daily.getStatDate()).isNotNull();
        assertThat(daily.getTotalScore()).isZero();
        assertThat(daily.getTotalChars()).isZero();
        assertThat(daily.getCorrectChars()).isZero();
        verifyNoInteractions(stringParentService, dictionaryPracticeClient);
    }

    @Test
    void resolveTriggerHintCoversBoundaries() {
        assertThat(GameRecordPostProcessServiceImpl.resolveTriggerHint(null, difficultyRule))
                .isEqualTo("SMOOTH_ROUND_PROGRESS");
        assertThat(GameRecordPostProcessServiceImpl.resolveTriggerHint(new BigDecimal("85"), difficultyRule))
                .isEqualTo("HIGH_ACCURACY_ADVANCE");
        assertThat(GameRecordPostProcessServiceImpl.resolveTriggerHint(new BigDecimal("0.9"), difficultyRule))
                .isEqualTo("HIGH_ACCURACY_ADVANCE");
        assertThat(GameRecordPostProcessServiceImpl.resolveTriggerHint(new BigDecimal("50"), difficultyRule))
                .isEqualTo("LOW_ACCURACY_ROLLBACK");
        assertThat(GameRecordPostProcessServiceImpl.resolveTriggerHint(new BigDecimal("70"), difficultyRule))
                .isEqualTo("SMOOTH_ROUND_PROGRESS");
    }

    @Test
    void stringParentsKeepTopScoredMonstersAndCreateRecord() {
        List<MonsterData> monsters = new ArrayList<>();
        monsters.add(monster(1, "abc", 100, 10));
        monsters.add(monster(2, "def", 100, 20));
        monsters.add(monster(3, "ghi", 50, 999));
        MonsterData noId = monster(null, "jkl", 999, 999);
        noId.setMonsterId(null);
        monsters.add(noId);
        monsters.add(monster(4, "  ", 999, 999));
        monsters.add(monster(5, null, 999, 999));
        when(stringParentService.findByUserId(USER_ID)).thenReturn(Optional.empty());
        stubModelParams(0.30, 0);

        service.process(USER_ID, record(0.85), new GameRecordUploadDTO(), monsters);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MonsterData>> monstersCaptor = ArgumentCaptor.forClass(List.class);
        verify(monsterDataService).saveAll(monstersCaptor.capture());
        List<MonsterData> parents = monstersCaptor.getValue();
        assertThat(parents).extracting(MonsterData::getMonsterId).containsExactly(2, 1);
        assertThat(parents).allMatch(m -> Boolean.TRUE.equals(m.getIsParent()));

        ArgumentCaptor<StringParent> parentCaptor = ArgumentCaptor.forClass(StringParent.class);
        verify(stringParentService).save(parentCaptor.capture());
        StringParent saved = parentCaptor.getValue();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getStrParents()).isEqualTo("2,1");
        assertThat(saved.getCreateTime()).isNotNull();
        assertThat(saved.getUpdateTime()).isNotNull();
    }

    @Test
    void stringParentsUpdateExistingRow() {
        MonsterData monster = monster(11, "xyz", 10, 1);
        StringParent existing = new StringParent();
        existing.setId(5);
        existing.setUserId(USER_ID);
        when(stringParentService.findByUserId(USER_ID)).thenReturn(Optional.of(existing));
        stubModelParams(0.30, 0);

        service.process(USER_ID, record(0.85), new GameRecordUploadDTO(), List.of(monster));

        ArgumentCaptor<StringParent> parentCaptor = ArgumentCaptor.forClass(StringParent.class);
        verify(stringParentService).save(parentCaptor.capture());
        assertThat(parentCaptor.getValue()).isSameAs(existing);
        assertThat(existing.getStrParents()).isEqualTo("11");
    }

    @Test
    void stringParentsSkipWhenNoCandidate() {
        MonsterData blank = monster(1, " ", 10, 1);
        stubModelParams(0.30, 0);

        service.process(USER_ID, record(0.85), new GameRecordUploadDTO(), List.of(blank));

        verifyNoInteractions(monsterDataService, stringParentService);
    }

    @Test
    void dictionaryPracticeAggregatesByWord() {
        GameRecordUploadDTO upload = new GameRecordUploadDTO();
        upload.setCustomDictIds(List.of(5));
        List<MonsterData> monsters = List.of(
                monsterWithErrors(1, "apple", 1),
                monsterWithErrors(2, "apple", 3),
                monsterWithErrors(3, "banana", 0),
                monsterWithErrors(4, "  ", 9));
        stubModelParams(0.30, 0);

        service.process(USER_ID, record(0.85), upload, monsters);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<DictionaryPracticeUpdateDTO.PracticeItem>> itemsCaptor =
                ArgumentCaptor.forClass(List.class);
        verify(dictionaryPracticeClient).recordPractice(eq(List.of(5)), itemsCaptor.capture());
        Map<String, DictionaryPracticeUpdateDTO.PracticeItem> byWord = itemsCaptor.getValue().stream()
                .collect(Collectors.toMap(DictionaryPracticeUpdateDTO.PracticeItem::getWord, item -> item));
        assertThat(byWord).containsOnlyKeys("apple", "banana");
        assertThat(byWord.get("apple").getPracticeCount()).isEqualTo(2);
        assertThat(byWord.get("apple").getErrorCount()).isEqualTo(4);
        assertThat(byWord.get("banana").getPracticeCount()).isEqualTo(1);
        assertThat(byWord.get("banana").getErrorCount()).isZero();
    }

    @Test
    void dictionaryPracticeSkipsWithoutDictIdsOrMonsters() {
        stubModelParams(0.30, 0);
        GameRecordUploadDTO noDict = new GameRecordUploadDTO();
        service.process(USER_ID, record(0.85), noDict, List.of(monster(1, "apple", 1, 1)));

        GameRecordUploadDTO withDict = new GameRecordUploadDTO();
        withDict.setCustomDictIds(List.of(5));
        service.process(USER_ID, record(0.85), withDict, List.of());

        verify(dictionaryPracticeClient, never()).recordPractice(anyList(), anyList());
    }

    @Test
    void modelParamsCandidateFallsBackToDefaults() {
        GameRecord record = record(0.85);
        ModelInitParams init = emptyInitParams();
        when(userModelService.findInitParams(MODE)).thenReturn(init);
        when(userModelService.findOrCreateUserModelParams(eq(USER_ID), eq(MODE), any()))
                .thenAnswer(invocation -> ((Supplier<UserModelParams>) invocation.getArgument(2)).get());

        service.process(USER_ID, record, new GameRecordUploadDTO(), List.of());

        ArgumentCaptor<UserModelParams> paramsCaptor = ArgumentCaptor.forClass(UserModelParams.class);
        verify(userModelService).saveUserModelParams(paramsCaptor.capture());
        UserModelParams params = paramsCaptor.getValue();
        assertThat(params.getUserId()).isEqualTo(USER_ID);
        assertThat(params.getGameMode()).isEqualTo(MODE);
        assertThat(params.getLastDifficulty()).isEqualByComparingTo("0.30");
        assertThat(params.getWeightRealAccuracy()).isEqualByComparingTo("0.35");
        assertThat(params.getWeightRealSpeed()).isEqualByComparingTo("0.25");
        assertThat(params.getWeightHistoryPeakSpeed()).isEqualByComparingTo("0.05");
        assertThat(params.getMaxAdjustRatio()).isEqualByComparingTo("0.30");
        assertThat(params.getSmoothAdjustCoeff()).isEqualByComparingTo("0.80");
        assertThat(params.getCrossoverRate()).isEqualByComparingTo("1");
        assertThat(params.getMutationRate()).isEqualByComparingTo("0.25");
        assertThat(params.getConsecutiveMismatchRound()).isZero();
        assertThat(params.getCreateTime()).isNotNull();
    }

    private void stubModelParams(double lastDifficulty, int mismatchRound) {
        UserModelParams params = new UserModelParams();
        params.setUserId(USER_ID);
        params.setGameMode(MODE);
        params.setLastDifficulty(BigDecimal.valueOf(lastDifficulty));
        params.setConsecutiveMismatchRound(mismatchRound);
        when(userModelService.findOrCreateUserModelParams(eq(USER_ID), any(), any())).thenReturn(params);
    }

    private GameRecord record(Double accuracyRatio) {
        GameRecord record = new GameRecord();
        record.setRecordId(321);
        record.setUserId(USER_ID);
        record.setGameMode(MODE);
        record.setRoundNum(10);
        record.setTotalScore(500);
        record.setTotalChars(100);
        record.setCorrectChars(95);
        record.setAvgSpeed(new BigDecimal("200.0"));
        record.setPeakSpeed(new BigDecimal("230.0"));
        record.setAvgAccuracy(new BigDecimal("85"));
        record.setPeakAccuracy(new BigDecimal("90"));
        record.setAccuracyRatio(accuracyRatio == null ? null : BigDecimal.valueOf(accuracyRatio));
        return record;
    }

    private MonsterData monster(Integer id, String target, int score, int survivalTime) {
        MonsterData monster = new MonsterData();
        monster.setMonsterId(id);
        monster.setTargetStr(target);
        monster.setScore(score);
        monster.setSurvivalTime(survivalTime);
        monster.setInputErrorCount(0);
        return monster;
    }

    private MonsterData monsterWithErrors(Integer id, String target, int errors) {
        MonsterData monster = monster(id, target, 10, 1);
        monster.setInputErrorCount(errors);
        return monster;
    }

    private ModelInitParams emptyInitParams() {
        ModelInitParams init = new ModelInitParams();
        init.setInitDifficulty(null);
        init.setWeightRealAccuracy(null);
        init.setWeightRealSpeed(null);
        init.setWeightCharErrorRate(null);
        init.setWeightHistoryAccuracy(null);
        init.setWeightHistoryPeakSpeed(null);
        init.setWeightErrorCharRatio(null);
        init.setWeightCurrentRound(null);
        init.setMaxAdjustRatio(null);
        init.setSmoothAdjustCoeff(null);
        return init;
    }
}
