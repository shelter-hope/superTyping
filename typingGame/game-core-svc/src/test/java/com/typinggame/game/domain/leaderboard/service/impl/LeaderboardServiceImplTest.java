package com.typinggame.game.domain.leaderboard.service.impl;

import com.typinggame.dto.leaderboard.LeaderboardDTO;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.game.domain.leaderboard.entity.LeaderboardEntry;
import com.typinggame.game.domain.leaderboard.repository.GameLeaderboardEntryRepository;
import com.typinggame.game.domain.record.entity.GameRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 排行榜查询与最佳成绩同步：客户端模式到库模式的兼容查询、排名编号、周期过滤、关键字检索与同分覆盖。
 * 仓储排序由数据库完成，这里只验证服务层对入参和结果的处理。
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LeaderboardServiceImplTest {

    @Mock
    private GameLeaderboardEntryRepository leaderboardEntryRepository;

    private LeaderboardServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new LeaderboardServiceImpl(leaderboardEntryRepository);
    }

    @Test
    void globalLeaderboardDefaultsToEndlessAndAssignsRanks() {
        when(leaderboardEntryRepository.findByGameModeInOrderByTotalScoreDesc(any(), any(PageRequest.class)))
                .thenReturn(List.of(entry(1, 7, "alice", 900), entry(2, 8, "bob", 800)));

        List<LeaderboardDTO> result = service.getGlobalLeaderboard(null, 10);

        assertThat(result).extracting(LeaderboardDTO::getRank).containsExactly(1, 2);
        assertThat(result.get(0).getUsername()).isEqualTo("alice");
        assertThat(result.get(0).getTotalScore()).isEqualTo(900);
        verify(leaderboardEntryRepository).findByGameModeInOrderByTotalScoreDesc(
                List.of("ENDLESS_ADAPT", "endless"), PageRequest.of(0, 10));
    }

    @Test
    void globalLeaderboardQueriesLegacyClientModeToo() {
        when(leaderboardEntryRepository.findByGameModeInOrderByTotalScoreDesc(any(), any(PageRequest.class)))
                .thenReturn(List.of(entry(1, 7, "alice", 900)));

        List<LeaderboardDTO> result = service.getGlobalLeaderboard("dictionary", 5);

        assertThat(result).hasSize(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> modesCaptor = ArgumentCaptor.forClass(List.class);
        verify(leaderboardEntryRepository).findByGameModeInOrderByTotalScoreDesc(modesCaptor.capture(),
                eq(PageRequest.of(0, 5)));
        assertThat(modesCaptor.getValue()).containsExactly("WORD_SOURCE", "dictionary");
    }

    @Test
    void globalLeaderboardUsesSingleQueryWhenModeAlreadyCanonical() {
        when(leaderboardEntryRepository.findByGameModeOrderByTotalScoreDesc(eq("LIMIT_TIME"), any(PageRequest.class)))
                .thenReturn(List.of());

        assertThat(service.getGlobalLeaderboard("LIMIT_TIME", 3)).isEmpty();

        verify(leaderboardEntryRepository, never()).findByGameModeInOrderByTotalScoreDesc(any(), any());
    }

    @Test
    void myRankReturnsEntryWithRankOrNull() {
        when(leaderboardEntryRepository.findByGameModeInOrderByTotalScoreDesc(any(), any(PageRequest.class)))
                .thenReturn(List.of(entry(1, 7, "alice", 900), entry(2, 8, "bob", 800)));

        LeaderboardDTO mine = service.getMyRank(8, "endless");

        assertThat(mine).isNotNull();
        assertThat(mine.getUserId()).isEqualTo(8);
        assertThat(mine.getRank()).isEqualTo(2);
        assertThat(service.getMyRank(99, "endless")).isNull();
    }

    @Test
    void periodLeaderboardFiltersByStartTime() {
        Date recent = new Date(System.currentTimeMillis() - 24L * 60 * 60 * 1000);
        Date stale = new Date(System.currentTimeMillis() - 10L * 24 * 60 * 60 * 1000);
        LeaderboardEntry fresh = entry(1, 7, "alice", 900);
        fresh.setCreateTime(recent);
        LeaderboardEntry old = entry(2, 8, "bob", 800);
        old.setCreateTime(stale);
        when(leaderboardEntryRepository.findByGameModeInOrderByTotalScoreDesc(any(), any(PageRequest.class)))
                .thenReturn(List.of(old, fresh));

        List<LeaderboardDTO> week = service.getLeaderboardByPeriod("endless", "week", 10);

        assertThat(week).extracting(LeaderboardDTO::getUsername).containsExactly("alice");
        verify(leaderboardEntryRepository).findByGameModeInOrderByTotalScoreDesc(
                List.of("ENDLESS_ADAPT", "endless"), PageRequest.of(0, 1000));
    }

    @Test
    void periodLeaderboardWithoutPeriodKeepsAllAndRespectsLimit() {
        LeaderboardEntry entry = entry(1, 7, "alice", 900);
        entry.setCreateTime(new Date(0));
        when(leaderboardEntryRepository.findByGameModeInOrderByTotalScoreDesc(any(), any(PageRequest.class)))
                .thenReturn(List.of(entry, entry(2, 8, "bob", 800)));

        assertThat(service.getLeaderboardByPeriod("endless", null, 1)).hasSize(1);
        assertThat(service.getLeaderboardByPeriod("endless", "unknown", 1)).hasSize(1);
        assertThat(service.getLeaderboardByPeriod("endless", "total", 5)).hasSize(2);
    }

    @Test
    void searchLeaderboardMatchesNameNicknameOrUserId() {
        LeaderboardEntry alice = entry(1, 7, "Alice", 900);
        alice.setNickname("小爱");
        LeaderboardEntry bob = entry(2, 8, "bob", 800);
        bob.setNickname("小明");
        when(leaderboardEntryRepository.findByGameModeInOrderByTotalScoreDesc(any(), any(PageRequest.class)))
                .thenReturn(List.of(alice, bob));

        assertThat(service.searchLeaderboard("ali", "endless")).extracting(LeaderboardDTO::getUsername)
                .containsExactly("Alice");
        assertThat(service.searchLeaderboard("小爱", "endless")).hasSize(1);
        assertThat(service.searchLeaderboard("8", "endless")).extracting(LeaderboardDTO::getUserId)
                .containsExactly(8);
        assertThat(service.searchLeaderboard("nobody", "endless")).isEmpty();
    }

    @Test
    void searchLeaderboardRejectsBlankKeywordWithoutQuerying() {
        assertThat(service.searchLeaderboard(null, "endless")).isEmpty();
        assertThat(service.searchLeaderboard("   ", "endless")).isEmpty();

        verifyNoInteractions(leaderboardEntryRepository);
    }

    @Test
    void userDetailsHandlesNullAndMissingUser() {
        when(leaderboardEntryRepository.findByGameModeInOrderByTotalScoreDesc(any(), any(PageRequest.class)))
                .thenReturn(List.of(entry(1, 7, "alice", 900)));

        assertThat(service.getUserDetails(null, "endless")).isNull();
        assertThat(service.getUserDetails(7, "endless")).isNotNull();
        assertThat(service.getUserDetails(8, "endless")).isNull();
    }

    @Test
    void syncBestEntrySavesFirstEntryWithProfileAndRecordFields() {
        when(leaderboardEntryRepository.findByUserIdAndGameMode(7, "ENDLESS_ADAPT")).thenReturn(List.of());

        service.syncBestEntry(record(7, 950), profile("alice", "小爱", "avatar.png"));

        ArgumentCaptor<LeaderboardEntry> captor = ArgumentCaptor.forClass(LeaderboardEntry.class);
        verify(leaderboardEntryRepository).save(captor.capture());
        LeaderboardEntry saved = captor.getValue();
        assertThat(saved.getRecordId()).isEqualTo(321);
        assertThat(saved.getUserId()).isEqualTo(7);
        assertThat(saved.getUsername()).isEqualTo("alice");
        assertThat(saved.getNickname()).isEqualTo("小爱");
        assertThat(saved.getAvatar()).isEqualTo("avatar.png");
        assertThat(saved.getGameMode()).isEqualTo("ENDLESS_ADAPT");
        assertThat(saved.getTotalScore()).isEqualTo(950);
        assertThat(saved.getRoundNum()).isEqualTo(10);
        assertThat(saved.getCreateTime()).isNotNull();
    }

    @Test
    void syncBestEntryOverwritesWhenScoreNotLower() {
        LeaderboardEntry existing = entry(11, 7, "old", 900);
        existing.setTotalScore(900);
        when(leaderboardEntryRepository.findByUserIdAndGameMode(7, "ENDLESS_ADAPT"))
                .thenReturn(List.of(existing));

        service.syncBestEntry(record(7, 900), profile("alice", "小爱", "avatar.png"));

        verify(leaderboardEntryRepository).save(existing);
        assertThat(existing.getEntryId()).isEqualTo(11);
        assertThat(existing.getUsername()).isEqualTo("alice");
        assertThat(existing.getTotalScore()).isEqualTo(900);
    }

    @Test
    void syncBestEntryKeepsHigherExistingScore() {
        LeaderboardEntry existing = entry(11, 7, "old", 1000);
        when(leaderboardEntryRepository.findByUserIdAndGameMode(7, "ENDLESS_ADAPT"))
                .thenReturn(List.of(existing));

        service.syncBestEntry(record(7, 900), profile("alice", "小爱", "avatar.png"));

        verify(leaderboardEntryRepository, never()).save(any(LeaderboardEntry.class));
        assertThat(existing.getUsername()).isEqualTo("old");
        assertThat(existing.getTotalScore()).isEqualTo(1000);
    }

    @Test
    void syncBestEntryIgnoresMissingRecordOrProfile() {
        service.syncBestEntry(null, profile("alice", "小爱", "avatar.png"));
        service.syncBestEntry(record(7, 900), null);

        verifyNoInteractions(leaderboardEntryRepository);
    }

    @Test
    void syncBestEntryTreatsNullScoreAsZero() {
        when(leaderboardEntryRepository.findByUserIdAndGameMode(7, "ENDLESS_ADAPT")).thenReturn(List.of());
        GameRecord record = record(7, null);

        service.syncBestEntry(record, profile("alice", null, null));

        ArgumentCaptor<LeaderboardEntry> captor = ArgumentCaptor.forClass(LeaderboardEntry.class);
        verify(leaderboardEntryRepository).save(captor.capture());
        assertThat(captor.getValue().getTotalScore()).isZero();
    }

    @Test
    void syncBestEntryUpdatesHighestExistingEntryWhenMultiple() {
        LeaderboardEntry lower = entry(1, 7, "a", 800);
        lower.setCreateTime(new Date(1_000L));
        LeaderboardEntry higher = entry(2, 7, "b", 900);
        higher.setCreateTime(new Date(2_000L));
        when(leaderboardEntryRepository.findByUserIdAndGameMode(7, "ENDLESS_ADAPT"))
                .thenReturn(List.of(lower, higher));

        service.syncBestEntry(record(7, 950), profile("alice", "小爱", "avatar.png"));

        // 以最高分那条作为覆盖目标，历史低分记录保持不动
        verify(leaderboardEntryRepository).save(higher);
        assertThat(higher.getTotalScore()).isEqualTo(950);
        assertThat(lower.getTotalScore()).isEqualTo(800);
    }

    private LeaderboardEntry entry(int entryId, int userId, String username, int score) {
        LeaderboardEntry entry = new LeaderboardEntry();
        entry.setEntryId(entryId);
        entry.setRecordId(entryId + 100);
        entry.setUserId(userId);
        entry.setUsername(username);
        entry.setNickname(username);
        entry.setGameMode("ENDLESS_ADAPT");
        entry.setTotalScore(score);
        entry.setRoundNum(10);
        entry.setAvgSpeed(new BigDecimal("200.0"));
        entry.setPeakSpeed(new BigDecimal("230.0"));
        entry.setAvgAccuracy(new BigDecimal("95.0"));
        entry.setPeakAccuracy(new BigDecimal("98.0"));
        entry.setGameDuration(60);
        entry.setCreateTime(new Date());
        return entry;
    }

    private GameRecord record(int userId, Integer score) {
        GameRecord record = new GameRecord();
        record.setRecordId(321);
        record.setUserId(userId);
        record.setGameMode("ENDLESS_ADAPT");
        record.setTotalScore(score);
        record.setRoundNum(10);
        record.setAvgSpeed(new BigDecimal("200.0"));
        record.setPeakSpeed(new BigDecimal("230.0"));
        record.setAvgAccuracy(new BigDecimal("95.0"));
        record.setPeakAccuracy(new BigDecimal("98.0"));
        record.setGameDuration(60);
        record.setCreateTime(new Date());
        return record;
    }

    private UserProfileDTO profile(String username, String nickname, String avatar) {
        UserProfileDTO profile = new UserProfileDTO();
        profile.setUserId(7);
        profile.setUsername(username);
        profile.setNickname(nickname);
        profile.setAvatar(avatar);
        return profile;
    }
}
