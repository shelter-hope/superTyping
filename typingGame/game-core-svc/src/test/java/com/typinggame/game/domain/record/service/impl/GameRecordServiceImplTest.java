package com.typinggame.game.domain.record.service.impl;

import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.game.GameRecordUploadDTO;
import com.typinggame.dto.game.GameRecordUploadResultDTO;
import com.typinggame.dto.game.MonsterDataDTO;
import com.typinggame.dto.stats.CharacterStatsBatchUpdateDTO;
import com.typinggame.dto.stats.CharacterStatsUpdateDTO;
import com.typinggame.dto.stats.KeyConfusionUpdateDTO;
import com.typinggame.dto.user.UserGameSummaryDTO;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.game.domain.game.entity.MonsterData;
import com.typinggame.game.domain.game.service.MonsterDataService;
import com.typinggame.game.domain.leaderboard.service.LeaderboardService;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.record.repository.GameRecordRepository;
import com.typinggame.game.domain.record.service.GameRecordPostProcessService;
import com.typinggame.game.domain.stats.service.CharacterStatsService;
import com.typinggame.game.domain.stats.service.KeyConfusionService;
import com.typinggame.game.support.client.UserProfileClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 对局记录结算与查询的用例行为：入参边界拦截、落库字段映射、派生服务编排与降级、归属校验。
 * 只验证服务自身编排，不启动 Spring 容器；下游仓储与客户端全部 Mock。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class GameRecordServiceImplTest {

    private static final Integer USER_ID = 7;

    @Mock
    private GameRecordRepository gameRecordRepository;
    @Mock
    private MonsterDataService monsterDataService;
    @Mock
    private LeaderboardService leaderboardService;
    @Mock
    private UserProfileClient userProfileClient;
    @Mock
    private GameRecordPostProcessService postProcessService;
    @Mock
    private CharacterStatsService characterStatsService;
    @Mock
    private KeyConfusionService keyConfusionService;

    private GameRecordServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new GameRecordServiceImpl(gameRecordRepository, monsterDataService, leaderboardService,
                userProfileClient, postProcessService, characterStatsService, keyConfusionService);
    }

    @Test
    void saveRecordRejectsNullPayload() {
        assertThatThrownBy(() -> service.saveRecord(USER_ID, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("游戏记录不能为空");
        verifyNoInteractions(gameRecordRepository);
    }

    @Test
    void saveRecordRejectsOutOfRangeScalarFields() {
        assertValidationFails(dto -> dto.setRoundNum(10_001), "轮次");
        assertValidationFails(dto -> dto.setTotalScore(-1), "总分");
        assertValidationFails(dto -> dto.setTotalChars(1_000_001), "总字符数");
        assertValidationFails(dto -> dto.setGameDuration(24 * 60 * 60 + 1), "游戏时长");
        assertValidationFails(dto -> dto.setAvgSpeed(new BigDecimal("10000.1")), "平均速度");
        assertValidationFails(dto -> dto.setPeakAccuracy(new BigDecimal("100.1")), "峰值准确率");
        assertValidationFails(dto -> dto.setAvgAccuracy(new BigDecimal("-0.1")), "平均准确率");
    }

    @Test
    void saveRecordRejectsCorrectCharsGreaterThanTotalChars() {
        GameRecordUploadDTO dto = validDto();
        dto.setTotalChars(100);
        dto.setCorrectChars(101);

        assertThatThrownBy(() -> service.saveRecord(USER_ID, dto))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("正确字符数不能大于总字符数");
    }

    @Test
    void saveRecordRejectsInvalidMonsters() {
        GameRecordUploadDTO tooMany = validDto();
        tooMany.setMonsters(Collections.nCopies(10_001, new MonsterDataDTO()));
        assertThatThrownBy(() -> service.saveRecord(USER_ID, tooMany))
                .hasMessageContaining("怪物数据数量不能超过");

        GameRecordUploadDTO withNull = validDto();
        withNull.setMonsters(Collections.singletonList(null));
        assertThatThrownBy(() -> service.saveRecord(USER_ID, withNull))
                .hasMessageContaining("怪物数据不能为空");

        GameRecordUploadDTO badSpeed = validDto();
        MonsterDataDTO monster = new MonsterDataDTO();
        monster.setSpeed(new BigDecimal("-1"));
        badSpeed.setMonsters(List.of(monster));
        assertThatThrownBy(() -> service.saveRecord(USER_ID, badSpeed))
                .hasMessageContaining("怪物速度");

        GameRecordUploadDTO badErrorCount = validDto();
        MonsterDataDTO errorMonster = new MonsterDataDTO();
        errorMonster.setTotalCount(5);
        errorMonster.setInputErrorCount(6);
        badErrorCount.setMonsters(List.of(errorMonster));
        assertThatThrownBy(() -> service.saveRecord(USER_ID, badErrorCount))
                .hasMessageContaining("怪物输入错误数不能大于输入总数");

        GameRecordUploadDTO longText = validDto();
        MonsterDataDTO longTextMonster = new MonsterDataDTO();
        longTextMonster.setTargetStr("a".repeat(201));
        longText.setMonsters(List.of(longTextMonster));
        assertThatThrownBy(() -> service.saveRecord(USER_ID, longText))
                .hasMessageContaining("怪物目标文本过长");
    }

    @Test
    void saveRecordRejectsTooManyCharacterStats() {
        GameRecordUploadDTO dto = validDto();
        dto.setCharacterStatsUpdates(Collections.nCopies(10_001, new CharacterStatsUpdateDTO()));

        assertThatThrownBy(() -> service.saveRecord(USER_ID, dto))
                .hasMessageContaining("字符统计数据数量不能超过");
    }

    @Test
    void saveRecordRejectsInvalidConfusions() {
        GameRecordUploadDTO tooMany = validDto();
        tooMany.setConfusions(Collections.nCopies(2_001, confusion("a", "s", 1)));
        assertThatThrownBy(() -> service.saveRecord(USER_ID, tooMany))
                .hasMessageContaining("按键混淆数据数量不能超过");

        GameRecordUploadDTO withNull = validDto();
        withNull.setConfusions(Collections.singletonList(null));
        assertThatThrownBy(() -> service.saveRecord(USER_ID, withNull))
                .hasMessageContaining("按键混淆数据不能为空");

        GameRecordUploadDTO multiChar = validDto();
        multiChar.setConfusions(List.of(confusion("ab", "s", 1)));
        assertThatThrownBy(() -> service.saveRecord(USER_ID, multiChar))
                .hasMessageContaining("按键混淆的字符必须为单个字符");

        GameRecordUploadDTO zeroCount = validDto();
        zeroCount.setConfusions(List.of(confusion("a", "s", 0)));
        assertThatThrownBy(() -> service.saveRecord(USER_ID, zeroCount))
                .hasMessageContaining("按键混淆次数超出允许范围");

        GameRecordUploadDTO hugeCount = validDto();
        hugeCount.setConfusions(List.of(confusion("a", "s", 1_001)));
        assertThatThrownBy(() -> service.saveRecord(USER_ID, hugeCount))
                .hasMessageContaining("按键混淆次数超出允许范围");
    }

    @Test
    void saveRecordMapsFieldsDerivesRatiosAndInvokesSideEffects() {
        GameRecordUploadDTO dto = validDto();
        dto.setGameMode("dictionary");
        dto.setAvgAccuracy(new BigDecimal("97.5"));
        dto.setGameDuration(90);
        dto.setCharacterStatsUpdates(List.of(new CharacterStatsUpdateDTO()));
        dto.setConfusions(List.of(confusion("a", "s", 2)));
        stubSuccessfulSave(new BigDecimal("3.25"));

        GameRecordUploadResultDTO result = service.saveRecord(USER_ID, dto);

        assertThat(result.getRecordId()).isEqualTo(321);
        assertThat(result.getCurrentDifficulty()).isEqualByComparingTo("3.25");

        GameRecord saved = captureSavedRecord();
        assertThat(saved.getUserId()).isEqualTo(USER_ID);
        assertThat(saved.getGameMode()).isEqualTo("WORD_SOURCE");
        assertThat(saved.getAccuracyRatio()).isEqualByComparingTo("0.9750");
        assertThat(saved.getGameDurationMs()).isEqualTo(90_000L);
        assertThat(saved.getDataVersion()).isEqualTo(1);
        assertThat(saved.getCreateTime()).isNotNull();

        ArgumentCaptor<CharacterStatsBatchUpdateDTO> statsCaptor =
                ArgumentCaptor.forClass(CharacterStatsBatchUpdateDTO.class);
        verify(characterStatsService).batchUpdate(eq(USER_ID), statsCaptor.capture());
        assertThat(statsCaptor.getValue().getUpdates()).hasSize(1);
        verify(keyConfusionService).batchUpdate(eq(USER_ID), anyList());
    }

    @Test
    void saveRecordKeepsClientProvidedVersionRatioAndDuration() {
        GameRecordUploadDTO dto = validDto();
        dto.setDataVersion(2);
        dto.setAccuracyRatio(new BigDecimal("0.8123"));
        dto.setGameDurationMs(45_000L);
        dto.setGameDuration(999);
        stubSuccessfulSave(BigDecimal.ONE);

        service.saveRecord(USER_ID, dto);

        GameRecord saved = captureSavedRecord();
        assertThat(saved.getDataVersion()).isEqualTo(2);
        assertThat(saved.getAccuracyRatio()).isEqualByComparingTo("0.8123");
        assertThat(saved.getGameDurationMs()).isEqualTo(45_000L);
    }

    @Test
    void saveRecordSkipsOptionalBatchesWhenEmpty() {
        GameRecordUploadDTO dto = validDto();
        dto.setCharacterStatsUpdates(List.of());
        dto.setConfusions(List.of());
        stubSuccessfulSave(null);

        service.saveRecord(USER_ID, dto);

        verify(characterStatsService, never()).batchUpdate(any(), any());
        verify(keyConfusionService, never()).batchUpdate(any(), any());
        verifyNoInteractions(monsterDataService);
    }

    @Test
    void saveRecordMapsMonsterDefaults() {
        GameRecordUploadDTO dto = validDto();
        MonsterDataDTO derived = new MonsterDataDTO();
        derived.setMonsterType("NORMAL");
        derived.setTotalCount(10);
        derived.setInputErrorCount(3);
        MonsterDataDTO explicit = new MonsterDataDTO();
        explicit.setMonsterType("SMART");
        explicit.setTotalCount(9);
        explicit.setInputErrorCount(4);
        explicit.setInputCount(8);
        explicit.setCorrectCount(6);
        explicit.setErrorCount(2);
        explicit.setIsParent(true);
        dto.setMonsters(List.of(derived, explicit));
        stubSuccessfulSave(BigDecimal.ONE);
        when(monsterDataService.saveAll(anyList())).thenAnswer(invocation -> invocation.getArgument(0));

        service.saveRecord(USER_ID, dto);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<MonsterData>> captor = ArgumentCaptor.forClass(List.class);
        verify(monsterDataService).saveAll(captor.capture());
        List<MonsterData> monsters = captor.getValue();
        assertThat(monsters).hasSize(2);
        assertThat(monsters.get(0).getRecordId()).isEqualTo(321);
        assertThat(monsters.get(0).getInputCount()).isEqualTo(10);
        assertThat(monsters.get(0).getCorrectCount()).isEqualTo(7);
        assertThat(monsters.get(0).getErrorCount()).isEqualTo(3);
        assertThat(monsters.get(0).getIsParent()).isFalse();
        assertThat(monsters.get(1).getInputCount()).isEqualTo(8);
        assertThat(monsters.get(1).getCorrectCount()).isEqualTo(6);
        assertThat(monsters.get(1).getErrorCount()).isEqualTo(2);
        assertThat(monsters.get(1).getIsParent()).isTrue();
    }

    @Test
    void saveRecordSyncsLeaderboardAndSummaryWhenProfileExists() {
        GameRecordUploadDTO dto = validDto();
        dto.setTotalScore(880);
        dto.setRoundNum(12);
        dto.setAvgSpeed(new BigDecimal("210.5"));
        dto.setAvgAccuracy(new BigDecimal("96.5"));
        dto.setPeakSpeed(new BigDecimal("240.0"));
        dto.setPeakAccuracy(new BigDecimal("99.0"));
        stubSuccessfulSave(BigDecimal.ONE);
        UserProfileDTO profile = new UserProfileDTO();
        profile.setUserId(USER_ID);
        when(userProfileClient.fetchProfile(USER_ID)).thenReturn(profile);

        service.saveRecord(USER_ID, dto);

        verify(leaderboardService).syncBestEntry(any(GameRecord.class), same(profile));
        ArgumentCaptor<UserGameSummaryDTO> summaryCaptor = ArgumentCaptor.forClass(UserGameSummaryDTO.class);
        verify(userProfileClient).applyGameSummary(eq(USER_ID), summaryCaptor.capture());
        UserGameSummaryDTO summary = summaryCaptor.getValue();
        assertThat(summary.getTotalScore()).isEqualTo(880);
        assertThat(summary.getRoundNum()).isEqualTo(12);
        assertThat(summary.getAvgSpeed()).isEqualByComparingTo("210.5");
        assertThat(summary.getPeakAccuracy()).isEqualByComparingTo("99.0");
    }

    @Test
    void saveRecordSkipsLeaderboardWhenProfileMissing() {
        stubSuccessfulSave(BigDecimal.ONE);
        when(userProfileClient.fetchProfile(USER_ID)).thenReturn(null);

        service.saveRecord(USER_ID, validDto());

        verifyNoInteractions(leaderboardService);
        verify(userProfileClient, never()).applyGameSummary(any(), any());
    }

    @Test
    void getRecordsUsesDateRangeFirstThenModeThenAll() {
        Date start = new Date(1_000L);
        Date end = new Date(2_000L);
        when(gameRecordRepository.findByUserIdAndCreateTimeBetween(eq(USER_ID), same(start), same(end), any(Pageable.class)))
                .thenReturn(List.of());
        when(gameRecordRepository.findByUserIdAndCreateTimeAfter(eq(USER_ID), same(start), any(Pageable.class)))
                .thenReturn(List.of());
        when(gameRecordRepository.findByUserIdAndGameMode(eq(USER_ID), eq("LIMIT_TIME"), any(Pageable.class)))
                .thenReturn(List.of());
        when(gameRecordRepository.findByUserId(eq(USER_ID), any(Pageable.class))).thenReturn(List.of());

        assertThat(service.getRecords(USER_ID, "limit", 20, start, end)).isEmpty();
        assertThat(service.getRecords(USER_ID, "limit", 20, start, null)).isEmpty();
        assertThat(service.getRecords(USER_ID, "limit", 20, null, null)).isEmpty();
        assertThat(service.getRecords(USER_ID, null, 20, null, null)).isEmpty();

        verify(gameRecordRepository).findByUserIdAndCreateTimeBetween(eq(USER_ID), same(start), same(end),
                any(Pageable.class));
        verify(gameRecordRepository).findByUserIdAndCreateTimeAfter(eq(USER_ID), same(start), any(Pageable.class));
        verify(gameRecordRepository).findByUserIdAndGameMode(eq(USER_ID), eq("LIMIT_TIME"), any(Pageable.class));
        verify(gameRecordRepository).findByUserId(eq(USER_ID), any(Pageable.class));
    }

    @Test
    void getAllRecordsRoutesByNumericSearchAndMode() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<GameRecord> empty = new PageImpl<>(List.of());
        when(gameRecordRepository.findAllByUserIdAndGameMode(eq(USER_ID), eq("WORD_SOURCE"), any(Pageable.class)))
                .thenReturn(empty);
        when(gameRecordRepository.findAllByUserId(eq(USER_ID), any(Pageable.class))).thenReturn(empty);
        when(gameRecordRepository.findByGameMode(eq("ENDLESS_ADAPT"), any(Pageable.class))).thenReturn(empty);
        when(gameRecordRepository.findAll(any(Pageable.class))).thenReturn(empty);

        assertThat(service.getAllRecords(pageable, "7", "dictionary")).isSameAs(empty);
        assertThat(service.getAllRecords(pageable, "7", "")).isSameAs(empty);
        assertThat(service.getAllRecords(pageable, "abc", "endless")).isSameAs(empty);
        assertThat(service.getAllRecords(pageable, null, null)).isSameAs(empty);

        verify(gameRecordRepository).findAllByUserIdAndGameMode(eq(USER_ID), eq("WORD_SOURCE"), same(pageable));
        verify(gameRecordRepository).findAllByUserId(eq(USER_ID), same(pageable));
        verify(gameRecordRepository).findByGameMode(eq("ENDLESS_ADAPT"), same(pageable));
        verify(gameRecordRepository).findAll(same(pageable));
    }

    @Test
    void updateRecordOnlyOverwritesProvidedFields() {
        GameRecord existing = new GameRecord();
        existing.setRecordId(55);
        existing.setTotalScore(100);
        existing.setRoundNum(3);
        existing.setAvgSpeed(new BigDecimal("100.0"));
        existing.setPeakSpeed(new BigDecimal("120.0"));
        existing.setAvgAccuracy(new BigDecimal("90.0"));
        existing.setPeakAccuracy(new BigDecimal("95.0"));
        when(gameRecordRepository.findById(55)).thenReturn(Optional.of(existing));

        GameRecord updates = new GameRecord();
        updates.setTotalScore(200);
        updates.setAvgAccuracy(new BigDecimal("98.0"));

        assertThat(service.updateRecord(55, updates)).isTrue();
        assertThat(existing.getTotalScore()).isEqualTo(200);
        assertThat(existing.getAvgAccuracy()).isEqualByComparingTo("98.0");
        assertThat(existing.getRoundNum()).isEqualTo(3);
        assertThat(existing.getPeakSpeed()).isEqualByComparingTo("120.0");
        verify(gameRecordRepository).save(existing);
    }

    @Test
    void updateRecordReturnsFalseWhenMissing() {
        when(gameRecordRepository.findById(anyInt())).thenReturn(Optional.empty());

        assertThat(service.updateRecord(404, new GameRecord())).isFalse();
        verify(gameRecordRepository, never()).save(any());
    }

    @Test
    void deleteRecordDelegatesToRepository() {
        service.deleteRecord(9);

        verify(gameRecordRepository).deleteById(9);
    }

    @Test
    void getRecordDetailReturnsRecordOrNull() {
        GameRecord record = new GameRecord();
        record.setRecordId(1);
        when(gameRecordRepository.findById(1)).thenReturn(Optional.of(record));
        when(gameRecordRepository.findById(2)).thenReturn(Optional.empty());

        assertThat(service.getRecordDetail(1L)).isSameAs(record);
        assertThat(service.getRecordDetail(2L)).isNull();
    }

    @Test
    void getRecordDetailChecksOwnership() {
        GameRecord record = new GameRecord();
        record.setRecordId(1);
        record.setUserId(USER_ID);
        when(gameRecordRepository.findById(1)).thenReturn(Optional.of(record));

        assertThat(service.getRecordDetail(1L, USER_ID)).isSameAs(record);
        assertThatThrownBy(() -> service.getRecordDetail(1L, USER_ID + 1))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("只能查看本人的对局记录");
    }

    @Test
    void getRecordDetailOwnershipAllowsMissingRecord() {
        when(gameRecordRepository.findById(1)).thenReturn(Optional.empty());

        assertThat(service.getRecordDetail(1L, USER_ID)).isNull();
    }

    @Test
    void getBestRecordMapsModeWithEndlessDefault() {
        GameRecord best = new GameRecord();
        when(gameRecordRepository.findTopByUserIdAndGameModeOrderByTotalScoreDesc(USER_ID, "LIMIT_TIME"))
                .thenReturn(best);
        when(gameRecordRepository.findTopByUserIdAndGameModeOrderByTotalScoreDesc(USER_ID, "ENDLESS_ADAPT"))
                .thenReturn(best);

        assertThat(service.getBestRecord(USER_ID, "limit")).isSameAs(best);
        assertThat(service.getBestRecord(USER_ID, null)).isSameAs(best);
    }

    private void assertValidationFails(java.util.function.Consumer<GameRecordUploadDTO> mutation, String expectedField) {
        GameRecordUploadDTO dto = validDto();
        mutation.accept(dto);

        assertThatThrownBy(() -> service.saveRecord(USER_ID, dto))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining(expectedField);
    }

    private void stubSuccessfulSave(BigDecimal difficulty) {
        when(gameRecordRepository.save(any(GameRecord.class))).thenAnswer(invocation -> {
            GameRecord record = invocation.getArgument(0);
            record.setRecordId(321);
            return record;
        });
        when(postProcessService.process(eq(USER_ID), any(GameRecord.class), any(GameRecordUploadDTO.class), anyList()))
                .thenReturn(difficulty);
        when(userProfileClient.fetchProfile(USER_ID)).thenReturn(null);
    }

    private GameRecord captureSavedRecord() {
        ArgumentCaptor<GameRecord> captor = ArgumentCaptor.forClass(GameRecord.class);
        verify(gameRecordRepository).save(captor.capture());
        return captor.getValue();
    }

    private GameRecordUploadDTO validDto() {
        GameRecordUploadDTO dto = new GameRecordUploadDTO();
        dto.setGameMode("endless");
        dto.setSelectedChars("lower");
        dto.setRoundNum(10);
        dto.setTotalScore(500);
        dto.setTotalChars(200);
        dto.setCorrectChars(190);
        dto.setAvgSpeed(new BigDecimal("180.0"));
        dto.setPeakSpeed(new BigDecimal("220.0"));
        dto.setAvgAccuracy(new BigDecimal("95.0"));
        dto.setPeakAccuracy(new BigDecimal("98.0"));
        dto.setGameDuration(60);
        dto.setMonsters(new ArrayList<>());
        return dto;
    }

    private KeyConfusionUpdateDTO confusion(String expected, String typed, int count) {
        KeyConfusionUpdateDTO dto = new KeyConfusionUpdateDTO();
        dto.setExpectedChar(expected);
        dto.setTypedChar(typed);
        dto.setCount(count);
        return dto;
    }
}
