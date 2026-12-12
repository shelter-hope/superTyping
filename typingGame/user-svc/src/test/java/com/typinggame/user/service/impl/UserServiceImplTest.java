package com.typinggame.user.service.impl;

import com.typinggame.dto.user.UserStatsDTO;
import com.typinggame.dto.user.UserUpdateDTO;
import com.typinggame.user.entity.UserDailyStats;
import com.typinggame.user.entity.UserInfo;
import com.typinggame.user.repository.UserDailyStatsRepository;
import com.typinggame.user.repository.UserInfoRepository;
import com.typinggame.user.support.storage.AvatarFileStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用户资料服务护栏：覆盖资料更新、头像上传校验、统计汇总按场次加权、日统计查询分支，
 * 以及单日统计无数据时必须返回空列表而非抛 NPE。
 */
class UserServiceImplTest {

    private final UserInfoRepository userInfoRepository = mock(UserInfoRepository.class);
    private final UserDailyStatsRepository userDailyStatsRepository = mock(UserDailyStatsRepository.class);
    private final AvatarFileStore avatarFileStore = mock(AvatarFileStore.class);
    private UserServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new UserServiceImpl();
        ReflectionTestUtils.setField(service, "userInfoRepository", userInfoRepository);
        ReflectionTestUtils.setField(service, "userDailyStatsRepository", userDailyStatsRepository);
        ReflectionTestUtils.setField(service, "avatarFileStore", avatarFileStore);
    }

    @Test
    void getUserByIdReturnsUserOrNull() {
        UserInfo user = user(7, "alice");
        when(userInfoRepository.findByUserId(7)).thenReturn(Optional.of(user));
        when(userInfoRepository.findByUserId(8)).thenReturn(Optional.empty());

        assertEquals(user, service.getUserById(7));
        assertNull(service.getUserById(8));
    }

    @Test
    void getUsersUsesKeywordSearchOnlyForNonBlankTerm() {
        Pageable pageable = PageRequest.of(0, 10);
        Page<UserInfo> page = new PageImpl<>(List.of(user(7, "alice")));
        when(userInfoRepository.findAll(pageable)).thenReturn(page);
        when(userInfoRepository.findByUsernameContainingOrNicknameContaining("ali", "ali", pageable)).thenReturn(page);

        assertEquals(page, service.getUsers(pageable, null));
        assertEquals(page, service.getUsers(pageable, "   "));
        assertEquals(page, service.getUsers(pageable, "ali"));
        verify(userInfoRepository).findByUsernameContainingOrNicknameContaining("ali", "ali", pageable);
    }

    @Test
    void updateUserOnlyWritesProvidedFields() {
        UserInfo user = user(7, "alice");
        user.setNickname("old");
        user.setSignature("old-sign");
        user.setAvatar("/old.png");
        when(userInfoRepository.findById(7)).thenReturn(Optional.of(user));
        when(userInfoRepository.save(any(UserInfo.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserUpdateDTO dto = new UserUpdateDTO();
        dto.setNickname("new");
        dto.setAvatar("/new.png");
        dto.setSignature("new-sign");
        dto.setUsername("");

        UserInfo updated = service.updateUser(7, dto);

        assertEquals("new", updated.getNickname());
        assertEquals("/new.png", updated.getAvatar());
        assertEquals("new-sign", updated.getSignature());
        // 空用户名不覆盖原账号，避免前端清空即丢失登录名
        assertEquals("alice", updated.getUsername());
    }

    @Test
    void updateUserAppliesNonEmptyUsername() {
        UserInfo user = user(7, "alice");
        when(userInfoRepository.findById(7)).thenReturn(Optional.of(user));
        when(userInfoRepository.save(any(UserInfo.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserUpdateDTO dto = new UserUpdateDTO();
        dto.setUsername("bob");

        assertEquals("bob", service.updateUser(7, dto).getUsername());
    }

    @Test
    void updateUserReturnsNullWhenUserMissing() {
        when(userInfoRepository.findById(7)).thenReturn(Optional.empty());

        assertNull(service.updateUser(7, new UserUpdateDTO()));
        verify(userInfoRepository, never()).save(any(UserInfo.class));
    }

    @Test
    void uploadAvatarRejectsMissingOrEmptyFile() {
        assertThrows(IllegalArgumentException.class, () -> service.uploadAvatar(7, null));

        MultipartFile empty = mock(MultipartFile.class);
        when(empty.isEmpty()).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> service.uploadAvatar(7, empty));
    }

    @Test
    void uploadAvatarRejectsUnsupportedContentType() {
        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getContentType()).thenReturn("text/plain");

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.uploadAvatar(7, file));
        assertEquals("仅支持 jpg、png、webp、gif 头像文件", error.getMessage());
    }

    @Test
    void uploadAvatarRejectsOversizedFile() {
        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getContentType()).thenReturn("image/png");
        when(file.getSize()).thenReturn(2L * 1024 * 1024 + 1);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.uploadAvatar(7, file));
        assertEquals("头像文件不能超过2MB", error.getMessage());
    }

    @Test
    void uploadAvatarRejectsUnknownUser() {
        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getContentType()).thenReturn("image/png");
        when(file.getSize()).thenReturn(1024L);
        when(userInfoRepository.findById(7)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> service.uploadAvatar(7, file));
        verify(avatarFileStore, never()).save(any(), any());
    }

    @Test
    void uploadAvatarStoresFileAndUpdatesAvatarUrl() {
        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getContentType()).thenReturn("image/jpeg");
        when(file.getSize()).thenReturn(1024L);
        UserInfo user = user(7, "alice");
        when(userInfoRepository.findById(7)).thenReturn(Optional.of(user));
        when(avatarFileStore.save(file, "jpg")).thenReturn("stored.jpg");
        when(userInfoRepository.save(any(UserInfo.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String url = service.uploadAvatar(7, file);

        assertEquals("/uploads/avatars/stored.jpg", url);
        assertEquals(url, user.getAvatar());
        assertNotNull(user.getUpdateTime());
        verify(userInfoRepository).save(user);
    }

    @Test
    void getUserGameStatsFillsStatsOrReturnsEmptyWhenMissing() {
        UserInfo user = user(7, "alice");
        user.setGameNum(12);
        user.setBestScore(900);
        user.setAvgAccuracy(BigDecimal.valueOf(88.5));
        when(userInfoRepository.findByUserId(7)).thenReturn(Optional.of(user));
        when(userInfoRepository.findByUserId(8)).thenReturn(Optional.empty());

        UserStatsDTO stats = service.getUserGameStats(7);
        assertEquals(7, stats.getUserId());
        assertEquals("alice", stats.getUsername());
        assertEquals(12, stats.getTotalGames());
        assertEquals(900, stats.getBestScore());
        assertEquals(88.5, stats.getAverageAccuracy(), 1e-9);
        assertNull(service.getUserGameStats(8).getUserId());
    }

    @Test
    void getUserGameStatsTreatsNullColumnsAsZero() {
        UserInfo user = user(7, "alice");
        user.setGameNum(null);
        user.setBestScore(null);
        user.setAvgAccuracy(null);
        when(userInfoRepository.findByUserId(7)).thenReturn(Optional.of(user));

        UserStatsDTO stats = service.getUserGameStats(7);

        assertEquals(0, stats.getTotalGames());
        assertEquals(0, stats.getBestScore());
        assertEquals(0.0, stats.getAverageAccuracy(), 1e-9);
    }

    @Test
    void updateUserRoleReturnsFalseWhenUserMissing() {
        UserInfo user = user(7, "alice");
        when(userInfoRepository.findById(7)).thenReturn(Optional.of(user));
        when(userInfoRepository.findById(8)).thenReturn(Optional.empty());
        when(userInfoRepository.save(any(UserInfo.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertTrue(service.updateUserRole(7, "admin"));
        assertEquals("admin", user.getRole());
        assertEquals(false, service.updateUserRole(8, "admin"));
    }

    @Test
    void deleteUserGameDataDelegatesToRepository() {
        service.deleteUserGameData(7);

        verify(userDailyStatsRepository).deleteByUserId(7);
    }

    @Test
    void getDailyStatsSupportsEveryQueryShape() {
        LocalDate day = LocalDate.of(2026, 12, 10);
        UserDailyStats stat = dailyStats(day);
        UserDailyStats second = dailyStats(day.plusDays(1));
        when(userDailyStatsRepository.findByUserIdAndStatDate(7, day)).thenReturn(Optional.of(stat));
        when(userDailyStatsRepository.findByUserIdAndStatDateBetween(7, day, day.plusDays(2)))
                .thenReturn(List.of(stat, second));
        when(userDailyStatsRepository.findByUserIdAndStatDateAfter(7, day)).thenReturn(List.of(second));
        when(userDailyStatsRepository.findByUserIdAndStatDateBefore(7, day)).thenReturn(List.of(stat));
        when(userDailyStatsRepository.findByUserId(7)).thenReturn(List.of(stat, second));

        assertEquals(List.of(stat), service.getDailyStats(7, day, null, null));
        assertEquals(2, service.getDailyStats(7, null, day, day.plusDays(2)).size());
        assertEquals(List.of(second), service.getDailyStats(7, null, day, null));
        assertEquals(List.of(stat), service.getDailyStats(7, null, null, day));
        assertEquals(2, service.getDailyStats(7, null, null, null).size());
    }

    @Test
    void getDailyStatsReturnsEmptyListForDayWithoutRecord() {
        LocalDate day = LocalDate.of(2026, 12, 10);
        when(userDailyStatsRepository.findByUserIdAndStatDate(7, day)).thenReturn(Optional.empty());

        // 修复前 List.of(null) 会抛 NPE，违反「空列表返回 []」契约
        assertTrue(service.getDailyStats(7, day, null, null).isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    void getDailyStatsSummaryWeightsByDailyGameCount() {
        LocalDate today = LocalDate.now();
        UserDailyStats first = new UserDailyStats();
        first.setGameCount(2);
        first.setTotalScore(100);
        first.setAvgSpeed(BigDecimal.valueOf(10));
        first.setAvgAccuracy(BigDecimal.valueOf(50));
        UserDailyStats second = new UserDailyStats();
        second.setGameCount(1);
        second.setTotalScore(50);
        second.setAvgSpeed(BigDecimal.valueOf(40));
        second.setAvgAccuracy(BigDecimal.valueOf(80));
        UserDailyStats blank = new UserDailyStats();
        when(userDailyStatsRepository.findByUserIdAndStatDateBetween(7, today.minusWeeks(1), today))
                .thenReturn(List.of(first, second, blank));

        Map<String, Object> summary = (Map<String, Object>) service.getDailyStatsSummary(7, "WEEK");

        assertEquals(3, summary.get("totalGames"));
        assertEquals(150, summary.get("totalScore"));
        assertEquals(20.0, (Double) summary.get("averageSpeed"), 1e-9);
        assertEquals(60.0, (Double) summary.get("averageAccuracy"), 1e-9);
        assertEquals("WEEK", summary.get("period"));
        assertEquals(today, summary.get("endDate"));
        assertEquals(today.minusWeeks(1), summary.get("startDate"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void getDailyStatsSummarySupportsMonthYearAndUnknownPeriod() {
        LocalDate today = LocalDate.now();
        when(userDailyStatsRepository.findByUserIdAndStatDateBetween(any(), any(), any())).thenReturn(List.of());

        Map<String, Object> month = (Map<String, Object>) service.getDailyStatsSummary(7, "month");
        assertEquals(today.minusMonths(1), month.get("startDate"));
        Map<String, Object> year = (Map<String, Object>) service.getDailyStatsSummary(7, "year");
        assertEquals(today.minusYears(1), year.get("startDate"));
        // 未知周期按周兜底，避免调用方拼错枚举直接报错
        Map<String, Object> fallback = (Map<String, Object>) service.getDailyStatsSummary(7, "unknown");
        assertEquals(today.minusWeeks(1), fallback.get("startDate"));
        assertEquals(0.0, (Double) fallback.get("averageSpeed"), 1e-9);
        assertEquals(0.0, (Double) fallback.get("averageAccuracy"), 1e-9);
    }

    private UserInfo user(Integer userId, String username) {
        UserInfo user = new UserInfo();
        user.setUserId(userId);
        user.setUsername(username);
        user.setNickname(username);
        user.setCreateTime(new Date());
        return user;
    }

    private UserDailyStats dailyStats(LocalDate day) {
        UserDailyStats stats = new UserDailyStats();
        stats.setUserId(7);
        stats.setStatDate(day);
        stats.setGameCount(1);
        return stats;
    }
}
