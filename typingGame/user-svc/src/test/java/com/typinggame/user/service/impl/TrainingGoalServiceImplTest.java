package com.typinggame.user.service.impl;

import com.typinggame.user.dto.TrainingGoalRequestDTO;
import com.typinggame.user.dto.TrainingGoalView;
import com.typinggame.user.entity.TrainingGoal;
import com.typinggame.user.entity.UserDailyStats;
import com.typinggame.user.repository.TrainingGoalRepository;
import com.typinggame.user.repository.UserDailyStatsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.DayOfWeek;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TrainingGoalServiceImplTest {

    private TrainingGoalRepository trainingGoalRepository;
    private UserDailyStatsRepository userDailyStatsRepository;
    private TrainingGoalServiceImpl service;

    @BeforeEach
    void setUp() {
        trainingGoalRepository = mock(TrainingGoalRepository.class);
        userDailyStatsRepository = mock(UserDailyStatsRepository.class);
        service = new TrainingGoalServiceImpl(trainingGoalRepository, userDailyStatsRepository);
    }

    private static TrainingGoal goal(int id, LocalDate start, LocalDate end, int targetGames, String targetAccuracy) {
        TrainingGoal goal = new TrainingGoal();
        goal.setGoalId(id);
        goal.setUserId(7);
        goal.setPeriodType(TrainingGoal.PERIOD_WEEK);
        goal.setTargetGames(targetGames);
        goal.setTargetAccuracy(targetAccuracy == null ? null : new BigDecimal(targetAccuracy));
        goal.setStartDate(start);
        goal.setEndDate(end);
        goal.setStatus(TrainingGoal.STATUS_ACTIVE);
        return goal;
    }

    private static UserDailyStats day(LocalDate date, int games, String accuracy) {
        UserDailyStats stat = new UserDailyStats();
        stat.setUserId(7);
        stat.setStatDate(date);
        stat.setGameCount(games);
        stat.setAvgAccuracy(new BigDecimal(accuracy));
        return stat;
    }

    @Test
    void returnsNullWhenNoActiveGoalInCurrentPeriod() {
        when(trainingGoalRepository
                .findTopByUserIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqualOrderByGoalIdDesc(
                        eq(7), eq(TrainingGoal.STATUS_ACTIVE), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(Optional.empty());

        assertNull(service.getCurrentGoal(7));
        assertNull(service.getCurrentGoal(null));
    }

    @Test
    void aggregatesWeightedAccuracyAndPeriodProgress() {
        LocalDate today = LocalDate.now();
        TrainingGoal goal = goal(1, today.minusDays(1), today.plusDays(2), 5, "95");
        when(trainingGoalRepository
                .findTopByUserIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqualOrderByGoalIdDesc(
                        eq(7), eq(TrainingGoal.STATUS_ACTIVE), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(Optional.of(goal));
        // 两天共 3 局：(90*2 + 96*1) / 3 = 92.0
        when(userDailyStatsRepository.findByUserIdAndStatDateBetween(eq(7), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(day(today.minusDays(1), 2, "90.0"), day(today, 1, "96.0")));

        TrainingGoalView view = service.getCurrentGoal(7);

        assertEquals(3, view.getGamesDone());
        assertEquals(new BigDecimal("92.0"), view.getAccuracy());
        assertEquals(60, view.getGamesProgressPercent());
        assertEquals(4, view.getDaysTotal());
        assertEquals(2, view.getDaysElapsed());
        assertEquals(2, view.getDaysLeft());
        assertFalse(view.getGamesAchieved());
        assertFalse(view.getAccuracyAchieved());
        assertFalse(view.getAchieved());
    }

    @Test
    void marksGoalAchievedWhenBothTargetsMet() {
        LocalDate today = LocalDate.now();
        TrainingGoal goal = goal(2, today.minusDays(2), today, 2, "90");
        when(trainingGoalRepository
                .findTopByUserIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqualOrderByGoalIdDesc(
                        eq(7), eq(TrainingGoal.STATUS_ACTIVE), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(Optional.of(goal));
        when(userDailyStatsRepository.findByUserIdAndStatDateBetween(eq(7), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(day(today, 2, "93.5")));

        TrainingGoalView view = service.getCurrentGoal(7);

        assertEquals(100, view.getGamesProgressPercent());
        assertEquals(new BigDecimal("93.5"), view.getAccuracy());
        assertTrue(view.getGamesAchieved());
        assertTrue(view.getAccuracyAchieved());
        assertTrue(view.getAchieved());
    }

    @Test
    void createsWeekGoalCoveringMondayToSundayAndArchivesPreviousActiveGoal() {
        LocalDate today = LocalDate.now();
        TrainingGoal previous = goal(10, today.minusWeeks(1), today.minusWeeks(1).plusDays(6), 3, null);
        when(trainingGoalRepository.findByUserIdAndPeriodTypeAndStartDate(eq(7), eq(TrainingGoal.PERIOD_WEEK), any(LocalDate.class)))
                .thenReturn(Optional.empty());
        when(trainingGoalRepository.findByUserIdAndStatus(7, TrainingGoal.STATUS_ACTIVE))
                .thenReturn(List.of(previous));
        when(trainingGoalRepository.save(any(TrainingGoal.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userDailyStatsRepository.findByUserIdAndStatDateBetween(eq(7), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());

        TrainingGoalRequestDTO request = new TrainingGoalRequestDTO();
        request.setPeriodType(TrainingGoal.PERIOD_WEEK);
        request.setTargetGames(5);
        request.setTargetAccuracy(new BigDecimal("96.5"));

        TrainingGoalView view = service.saveCurrentGoal(7, request);

        ArgumentCaptor<TrainingGoal> captor = ArgumentCaptor.forClass(TrainingGoal.class);
        // 先归档旧目标、再保存新目标，共两次 save
        verify(trainingGoalRepository, times(2)).save(captor.capture());
        TrainingGoal saved = captor.getAllValues().stream()
                .filter(item -> Integer.valueOf(5).equals(item.getTargetGames()))
                .findFirst()
                .orElseThrow();
        assertEquals(today.with(DayOfWeek.MONDAY), saved.getStartDate());
        assertEquals(today.with(DayOfWeek.MONDAY).plusDays(6), saved.getEndDate());
        assertEquals(TrainingGoal.STATUS_ACTIVE, saved.getStatus());
        assertEquals(5, saved.getTargetGames());
        assertEquals(0, view.getGamesDone());
        assertNull(view.getAccuracy());
        assertEquals(TrainingGoal.STATUS_ARCHIVED, previous.getStatus());
    }

    @Test
    void createsMonthGoalCoveringWholeMonth() {
        LocalDate today = LocalDate.now();
        when(trainingGoalRepository.findByUserIdAndPeriodTypeAndStartDate(eq(7), eq(TrainingGoal.PERIOD_MONTH), any(LocalDate.class)))
                .thenReturn(Optional.empty());
        when(trainingGoalRepository.findByUserIdAndStatus(7, TrainingGoal.STATUS_ACTIVE)).thenReturn(List.of());
        when(trainingGoalRepository.save(any(TrainingGoal.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userDailyStatsRepository.findByUserIdAndStatDateBetween(eq(7), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());

        TrainingGoalRequestDTO request = new TrainingGoalRequestDTO();
        request.setPeriodType(TrainingGoal.PERIOD_MONTH);
        request.setTargetGames(20);

        service.saveCurrentGoal(7, request);

        ArgumentCaptor<TrainingGoal> captor = ArgumentCaptor.forClass(TrainingGoal.class);
        verify(trainingGoalRepository).save(captor.capture());
        assertEquals(today.withDayOfMonth(1), captor.getValue().getStartDate());
        assertEquals(today.withDayOfMonth(today.lengthOfMonth()), captor.getValue().getEndDate());
        assertNull(captor.getValue().getTargetAccuracy());
    }

    @Test
    void rejectsNullUserOrRequest() {
        TrainingGoalRequestDTO request = new TrainingGoalRequestDTO();
        request.setPeriodType(TrainingGoal.PERIOD_WEEK);
        request.setTargetGames(3);

        assertThrows(IllegalArgumentException.class, () -> service.saveCurrentGoal(null, request));
        assertThrows(IllegalArgumentException.class, () -> service.saveCurrentGoal(7, null));
        verify(trainingGoalRepository, never()).save(any(TrainingGoal.class));
    }

    @Test
    void nullTargetsYieldZeroProgressAndKeepExistingActiveRow() {
        LocalDate today = LocalDate.now();
        LocalDate monday = today.with(DayOfWeek.MONDAY);
        TrainingGoal existing = goal(10, monday, monday.plusDays(6), 4, null);
        when(trainingGoalRepository.findByUserIdAndPeriodTypeAndStartDate(eq(7), eq(TrainingGoal.PERIOD_WEEK), any(LocalDate.class)))
                .thenReturn(Optional.of(existing));
        when(trainingGoalRepository.findByUserIdAndStatus(7, TrainingGoal.STATUS_ACTIVE))
                .thenReturn(List.of(existing));
        when(trainingGoalRepository.save(any(TrainingGoal.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userDailyStatsRepository.findByUserIdAndStatDateBetween(eq(7), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());

        TrainingGoalRequestDTO request = new TrainingGoalRequestDTO();
        request.setPeriodType(TrainingGoal.PERIOD_WEEK);

        TrainingGoalView view = service.saveCurrentGoal(7, request);

        // 同一目标行不应被归档（continue 分支），空目标按 0 进度返回
        assertEquals(TrainingGoal.STATUS_ACTIVE, existing.getStatus());
        assertEquals(0, view.getGamesDone());
        assertEquals(0, view.getGamesProgressPercent());
        assertNull(view.getAccuracy());
        assertFalse(view.getGamesAchieved());
        verify(trainingGoalRepository, times(1)).save(existing);
    }

    @Test
    void rejectsUnknownPeriodType() {
        TrainingGoalRequestDTO request = new TrainingGoalRequestDTO();
        request.setPeriodType("YEAR");
        request.setTargetGames(3);

        assertThrows(IllegalArgumentException.class, () -> service.saveCurrentGoal(7, request));
        verify(trainingGoalRepository, never()).save(any(TrainingGoal.class));
    }
}
