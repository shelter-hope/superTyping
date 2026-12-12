package com.typinggame.user.service.impl;

import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.user.DailyStatsUpdateDTO;
import com.typinggame.dto.user.UserGameSummaryDTO;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.user.dto.InternalUserCreateDTO;
import com.typinggame.user.entity.UserDailyStats;
import com.typinggame.user.entity.UserInfo;
import com.typinggame.user.repository.FriendRelationRepository;
import com.typinggame.user.repository.TrainingGoalRepository;
import com.typinggame.user.repository.UserAppConfigRepository;
import com.typinggame.user.repository.UserDailyStatsRepository;
import com.typinggame.user.repository.UserInfoRepository;
import com.typinggame.user.repository.UserInfoSnapshotRepository;
import com.typinggame.user.service.UserRegistrationInitService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InternalUserServiceImplTest {

    private UserInfoRepository userInfoRepository;
    private UserDailyStatsRepository userDailyStatsRepository;
    private UserAppConfigRepository userAppConfigRepository;
    private TrainingGoalRepository trainingGoalRepository;
    private UserInfoSnapshotRepository userInfoSnapshotRepository;
    private FriendRelationRepository friendRelationRepository;
    private UserRegistrationInitService userRegistrationInitService;
    private InternalUserServiceImpl service;

    @BeforeEach
    void setUp() {
        userInfoRepository = mock(UserInfoRepository.class);
        userDailyStatsRepository = mock(UserDailyStatsRepository.class);
        userAppConfigRepository = mock(UserAppConfigRepository.class);
        trainingGoalRepository = mock(TrainingGoalRepository.class);
        userInfoSnapshotRepository = mock(UserInfoSnapshotRepository.class);
        friendRelationRepository = mock(FriendRelationRepository.class);
        userRegistrationInitService = mock(UserRegistrationInitService.class);
        service = new InternalUserServiceImpl(userInfoRepository, userDailyStatsRepository,
                userAppConfigRepository, trainingGoalRepository, userInfoSnapshotRepository,
                friendRelationRepository, userRegistrationInitService);
    }

    private static UserInfo user(int id, String nickname) {
        UserInfo user = new UserInfo();
        user.setUserId(id);
        user.setUsername("u" + id);
        user.setNickname(nickname);
        user.setAvatar("/avatar/" + id + ".png");
        user.setStatus(UserInfo.STATUS_ACTIVE);
        user.setEnabled(true);
        user.setBestScore(100);
        user.setGameNum(2);
        return user;
    }

    @Test
    void profileMapsPublicFieldsOnly() {
        when(userInfoRepository.findById(1)).thenReturn(Optional.of(user(1, "爱丽丝")));

        UserProfileDTO profile = service.getProfile(1);

        assertEquals(1, profile.getUserId());
        assertEquals("u1", profile.getUsername());
        assertEquals("爱丽丝", profile.getNickname());
        assertEquals("/avatar/1.png", profile.getAvatar());
        assertEquals(100, profile.getBestScore());
        assertEquals(2, profile.getGameNum());
    }

    @Test
    void profileReturnsNullWhenMissingOrIdNull() {
        when(userInfoRepository.findById(9)).thenReturn(Optional.empty());
        assertNull(service.getProfile(9));
        assertNull(service.getProfile(null));
    }

    @Test
    void profilesDedupesAndSkipsAbsentUsers() {
        when(userInfoRepository.findAllById(List.of(1, 2, 3))).thenReturn(List.of(user(1, "一"), user(2, "二")));

        List<UserProfileDTO> profiles = service.getProfiles(List.of(1, 2, 1, 3));

        assertEquals(2, profiles.size());
        assertEquals(1, profiles.get(0).getUserId());
        assertEquals(2, profiles.get(1).getUserId());
    }

    @Test
    void applyGameSummaryAccumulatesAverageWhenHistoryExists() {
        UserInfo existing = user(10, "十");
        existing.setAvgSpeed(bd("90"));
        existing.setAvgAccuracy(bd("0.8"));
        when(userInfoRepository.findById(10)).thenReturn(Optional.of(existing));
        when(userInfoRepository.save(any(UserInfo.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.applyGameSummary(10, new UserGameSummaryDTO(0, 1, bd("120"), bd("0.5"), bd("130"), bd("0.6")));

        // 旧均值 90 × 2 场 + 120，共 3 场 = 100.00；准确率同理
        assertEquals(bd("100.00"), existing.getAvgSpeed());
        assertEquals(bd("0.70"), existing.getAvgAccuracy());
        assertEquals(3, existing.getGameNum());
    }

    @Test
    void applyGameSummaryKeepsBestWhenScoreLower() {
        UserInfo existing = user(5, "五");
        when(userInfoRepository.findById(5)).thenReturn(Optional.of(existing));
        when(userInfoRepository.save(any(UserInfo.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.applyGameSummary(5, new UserGameSummaryDTO(60, 3, bd("80"), bd("0.7"), bd("120"), bd("0.75")));

        assertEquals(100, existing.getBestScore());
        assertEquals(3, existing.getGameNum());
        assertEquals(bd("80"), existing.getAvgSpeed());
        verify(userInfoRepository).save(existing);
    }

    @Test
    void applyGameSummaryPromotesBestAndAccumulatesGames() {
        UserInfo existing = user(6, "六");
        when(userInfoRepository.findById(6)).thenReturn(Optional.of(existing));
        when(userInfoRepository.save(any(UserInfo.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.applyGameSummary(6, new UserGameSummaryDTO(520, 9, bd("95"), bd("0.88"), bd("140"), bd("0.92")));

        assertEquals(520, existing.getBestScore());
        assertEquals(9, existing.getBestRound());
        assertEquals(bd("140"), existing.getBestSpeed());
        assertEquals(bd("0.92"), existing.getBestAccuracy());
        assertEquals(3, existing.getGameNum());
    }

    @Test
    void existsHandlesNullAndUnknownUsers() {
        assertFalse(service.exists(null));
        when(userInfoRepository.existsById(7)).thenReturn(true);
        assertTrue(service.exists(7));
    }

    @Test
    void deleteUserClearsAllOwnedData() {
        UserInfo existing = user(12, "十二");
        when(userInfoRepository.findById(12)).thenReturn(Optional.of(existing));

        assertTrue(service.deleteUser(12));

        verify(userAppConfigRepository).deleteByUserId(12);
        verify(userDailyStatsRepository).deleteByUserId(12);
        verify(trainingGoalRepository).deleteByUserId(12);
        verify(userInfoSnapshotRepository).deleteByUserId(12);
        verify(friendRelationRepository).deleteByUserIdOrFriendUserId(12, 12);
        verify(userInfoRepository).delete(existing);
    }

    @Test
    void deleteUserIsIdempotentWhenMissing() {
        when(userInfoRepository.findById(13)).thenReturn(Optional.empty());
        assertFalse(service.deleteUser(13));
    }

    @Test
    void applyGameSummaryReturnsNullWhenUserMissing() {
        when(userInfoRepository.findById(8)).thenReturn(Optional.empty());
        assertNull(service.applyGameSummary(8, new UserGameSummaryDTO(1, 1, bd("1"), bd("1"), bd("1"), bd("1"))));
    }

    @Test
    void upsertDailyStatsCreatesRowForNewDay() {
        LocalDate day = LocalDate.of(2026, 10, 30);
        when(userDailyStatsRepository.findByUserIdAndStatDate(3, day)).thenReturn(Optional.empty());
        when(userDailyStatsRepository.save(any(UserDailyStats.class))).thenAnswer(inv -> inv.getArgument(0));

        service.upsertDailyStats(3, update(day, 120, 100, 80, "92.5", "0.86", "110", "0.9"));

        ArgumentCaptor<UserDailyStats> captor = ArgumentCaptor.forClass(UserDailyStats.class);
        verify(userDailyStatsRepository).save(captor.capture());
        UserDailyStats saved = captor.getValue();
        assertEquals(3, saved.getUserId());
        assertEquals(day, saved.getStatDate());
        assertEquals(1, saved.getGameCount());
        assertEquals(120, saved.getTotalScore());
        assertEquals(bd("92.50"), saved.getAvgSpeed());
        assertEquals(bd("0.86"), saved.getAvgAccuracy());
        assertEquals("ENDLESS", saved.getGameMode());
    }

    @Test
    void upsertDailyStatsAccumulatesAndKeepsPeaks() {
        LocalDate day = LocalDate.of(2026, 10, 30);
        UserDailyStats existing = new UserDailyStats();
        existing.setUserId(4);
        existing.setStatDate(day);
        existing.setGameCount(1);
        existing.setTotalScore(200);
        existing.setTotalChars(150);
        existing.setCorrectChars(120);
        existing.setAvgSpeed(bd("100"));
        existing.setAvgAccuracy(bd("0.80"));
        existing.setPeakSpeed(bd("105"));
        existing.setPeakAccuracy(bd("0.82"));
        when(userDailyStatsRepository.findByUserIdAndStatDate(4, day)).thenReturn(Optional.of(existing));
        when(userDailyStatsRepository.save(any(UserDailyStats.class))).thenAnswer(inv -> inv.getArgument(0));

        service.upsertDailyStats(4, update(day, 100, 60, 50, "120", "0.90", "100", "0.88"));

        assertEquals(2, existing.getGameCount());
        assertEquals(300, existing.getTotalScore());
        assertEquals(210, existing.getTotalChars());
        assertEquals(170, existing.getCorrectChars());
        // 加权：(100*1 + 120) / 2 = 110
        assertEquals(bd("110.00"), existing.getAvgSpeed());
        assertEquals(bd("0.85"), existing.getAvgAccuracy());
        assertEquals(bd("105"), existing.getPeakSpeed());
        assertEquals(bd("0.88"), existing.getPeakAccuracy());
    }

    @Test
    void profileBatchAndAllIdsHandleEmptyNullAndRepositoryDelegation() {
        assertEquals(List.of(), service.getProfiles(null));
        assertEquals(List.of(), service.getProfiles(List.of()));
        assertEquals(List.of(), service.getProfiles(java.util.Arrays.asList((Integer) null)));

        when(userInfoRepository.findAllUserIds()).thenReturn(List.of(1, 2));
        assertEquals(List.of(1, 2), service.getAllUserIds());
    }

    @Test
    void applyGameSummaryHandlesNullInputsAndFreshUser() {
        assertNull(service.applyGameSummary(null, new UserGameSummaryDTO(1, 1, bd("1"), bd("1"), bd("1"), bd("1"))));
        assertNull(service.applyGameSummary(1, null));

        UserInfo fresh = new UserInfo();
        fresh.setUserId(2);
        when(userInfoRepository.findById(2)).thenReturn(Optional.of(fresh));
        when(userInfoRepository.save(any(UserInfo.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.applyGameSummary(2, new UserGameSummaryDTO(50, 1, bd("70"), bd("0.6"), bd("80"), bd("0.65")));

        // 无历史时直接采用本局值，不把缺失历史当 0 摊低均值
        assertEquals(50, fresh.getBestScore());
        assertEquals(1, fresh.getGameNum());
        assertEquals(bd("70"), fresh.getAvgSpeed());
        assertEquals(bd("0.6"), fresh.getAvgAccuracy());
        assertEquals(bd("0.65"), fresh.getPeakAccuracy());
    }

    @Test
    void upsertDailyStatsSkipsNullInputsAndDefaultsMissingDate() {
        service.upsertDailyStats(null, update(LocalDate.of(2026, 1, 1), 1, 1, 1, "1", "1", "1", "1"));
        service.upsertDailyStats(1, null);

        when(userDailyStatsRepository.findByUserIdAndStatDate(eq(5), any(LocalDate.class)))
                .thenReturn(Optional.empty());
        when(userDailyStatsRepository.save(any(UserDailyStats.class))).thenAnswer(inv -> inv.getArgument(0));

        service.upsertDailyStats(5, update(null, 10, 5, 4, "60", "0.8", "70", "0.85"));

        ArgumentCaptor<UserDailyStats> captor = ArgumentCaptor.forClass(UserDailyStats.class);
        verify(userDailyStatsRepository).save(captor.capture());
        assertEquals(LocalDate.now(), captor.getValue().getStatDate());
    }

    @Test
    void createUserRejectsDuplicateAndTranslatesConstraintRace() {
        when(userInfoRepository.findByUsername("dup")).thenReturn(Optional.of(user(1, "已有")));
        InternalUserCreateDTO duplicate = new InternalUserCreateDTO();
        duplicate.setUsername("dup");
        duplicate.setNickname("重复");
        BusinessException conflict = assertThrows(BusinessException.class, () -> service.createUser(duplicate));
        assertEquals(409, conflict.getCode());

        InternalUserCreateDTO race = new InternalUserCreateDTO();
        race.setUsername("race");
        race.setNickname("并发");
        when(userInfoRepository.findByUsername("race")).thenReturn(Optional.empty());
        when(userInfoRepository.save(any(UserInfo.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate username"));
        assertEquals(409, assertThrows(BusinessException.class, () -> service.createUser(race)).getCode());
    }

    @Test
    void createUserPersistsProfileAndRunsRegistrationInit() {
        InternalUserCreateDTO create = new InternalUserCreateDTO();
        create.setUsername("newbie");
        create.setNickname("新同学");
        when(userInfoRepository.findByUsername("newbie")).thenReturn(Optional.empty());
        when(userInfoRepository.save(any(UserInfo.class))).thenAnswer(invocation -> {
            UserInfo saved = invocation.getArgument(0);
            saved.setUserId(33);
            return saved;
        });

        UserProfileDTO profile = service.createUser(create);

        assertEquals(33, profile.getUserId());
        assertEquals("newbie", profile.getUsername());
        assertEquals("新同学", profile.getNickname());
        verify(userRegistrationInitService).initForNewUser(any(UserInfo.class));
    }

    @Test
    void deleteUserRejectsNullId() {
        assertFalse(service.deleteUser(null));
    }

    @Test
    void usernameLookupAndLoginTouchHandleNullAndMissingRows() {
        assertNull(service.getByUsername(null));
        assertNull(service.getByUsername("  "));
        when(userInfoRepository.findByUsername("ghost")).thenReturn(Optional.empty());
        assertNull(service.getByUsername("ghost"));

        service.touchLastLogin(null);
        when(userInfoRepository.findById(14)).thenReturn(Optional.empty());
        service.touchLastLogin(14);
        verify(userInfoRepository, org.mockito.Mockito.never()).save(any(UserInfo.class));

        UserInfo existing = user(15, "十五");
        when(userInfoRepository.findById(15)).thenReturn(Optional.of(existing));
        service.touchLastLogin(15);
        assertTrue(existing.getLastLoginTime() != null);
        verify(userInfoRepository).save(existing);
    }

    private static DailyStatsUpdateDTO update(LocalDate day, int score, int totalChars, int correctChars,
                                              String avgSpeed, String avgAccuracy, String peakSpeed, String peakAccuracy) {
        DailyStatsUpdateDTO dto = new DailyStatsUpdateDTO();
        dto.setStatDate(day);
        dto.setGameMode("ENDLESS");
        dto.setTotalScore(score);
        dto.setTotalChars(totalChars);
        dto.setCorrectChars(correctChars);
        dto.setAvgSpeed(bd(avgSpeed));
        dto.setAvgAccuracy(bd(avgAccuracy));
        dto.setPeakSpeed(bd(peakSpeed));
        dto.setPeakAccuracy(bd(peakAccuracy));
        return dto;
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }
}
