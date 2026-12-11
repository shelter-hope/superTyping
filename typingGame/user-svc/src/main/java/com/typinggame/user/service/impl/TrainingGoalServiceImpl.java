package com.typinggame.user.service.impl;

import com.typinggame.user.dto.TrainingGoalRequestDTO;
import com.typinggame.user.dto.TrainingGoalView;
import com.typinggame.user.entity.TrainingGoal;
import com.typinggame.user.entity.UserDailyStats;
import com.typinggame.user.repository.TrainingGoalRepository;
import com.typinggame.user.repository.UserDailyStatsRepository;
import com.typinggame.user.service.TrainingGoalService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/**
 * 训练目标实现：目标本身落库，进度按周期内 user_daily_stats 聚合，保证与个人/后台统计同源。
 */
@Service
public class TrainingGoalServiceImpl implements TrainingGoalService {

    private final TrainingGoalRepository trainingGoalRepository;
    private final UserDailyStatsRepository userDailyStatsRepository;

    public TrainingGoalServiceImpl(TrainingGoalRepository trainingGoalRepository,
                                   UserDailyStatsRepository userDailyStatsRepository) {
        this.trainingGoalRepository = trainingGoalRepository;
        this.userDailyStatsRepository = userDailyStatsRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public TrainingGoalView getCurrentGoal(Integer userId) {
        if (userId == null) {
            return null;
        }
        LocalDate today = LocalDate.now();
        return trainingGoalRepository
                .findTopByUserIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqualOrderByGoalIdDesc(
                        userId, TrainingGoal.STATUS_ACTIVE, today, today)
                .map(goal -> toView(goal, today))
                .orElse(null);
    }

    @Override
    @Transactional
    public TrainingGoalView saveCurrentGoal(Integer userId, TrainingGoalRequestDTO request) {
        if (userId == null || request == null) {
            throw new IllegalArgumentException("训练目标参数不能为空");
        }
        LocalDate today = LocalDate.now();
        LocalDate startDate = startOf(request.getPeriodType(), today);
        LocalDate endDate = endOf(request.getPeriodType(), today);

        TrainingGoal goal = trainingGoalRepository
                .findByUserIdAndPeriodTypeAndStartDate(userId, request.getPeriodType(), startDate)
                .orElseGet(TrainingGoal::new);
        goal.setUserId(userId);
        goal.setPeriodType(request.getPeriodType());
        goal.setTargetGames(request.getTargetGames());
        goal.setTargetAccuracy(request.getTargetAccuracy());
        goal.setStartDate(startDate);
        goal.setEndDate(endDate);
        goal.setStatus(TrainingGoal.STATUS_ACTIVE);
        Date now = new Date();
        if (goal.getGoalId() == null) {
            goal.setCreateTime(now);
        }
        goal.setUpdateTime(now);

        // 同一用户只保留一个生效目标：切换周期（周→月）时归档旧的，避免当前目标出现多条
        for (TrainingGoal active : trainingGoalRepository.findByUserIdAndStatus(userId, TrainingGoal.STATUS_ACTIVE)) {
            if (Objects.equals(active.getGoalId(), goal.getGoalId())) {
                continue;
            }
            active.setStatus(TrainingGoal.STATUS_ARCHIVED);
            active.setUpdateTime(now);
            trainingGoalRepository.save(active);
        }

        return toView(trainingGoalRepository.save(goal), today);
    }

    private LocalDate startOf(String periodType, LocalDate today) {
        if (TrainingGoal.PERIOD_WEEK.equals(periodType)) {
            return today.with(DayOfWeek.MONDAY);
        }
        if (TrainingGoal.PERIOD_MONTH.equals(periodType)) {
            return today.withDayOfMonth(1);
        }
        throw new IllegalArgumentException("周期类型仅支持 WEEK 或 MONTH");
    }

    private LocalDate endOf(String periodType, LocalDate today) {
        if (TrainingGoal.PERIOD_WEEK.equals(periodType)) {
            return startOf(periodType, today).plusDays(6);
        }
        if (TrainingGoal.PERIOD_MONTH.equals(periodType)) {
            return today.withDayOfMonth(today.lengthOfMonth());
        }
        throw new IllegalArgumentException("周期类型仅支持 WEEK 或 MONTH");
    }

    private TrainingGoalView toView(TrainingGoal goal, LocalDate today) {
        int daysTotal = (int) ChronoUnit.DAYS.between(goal.getStartDate(), goal.getEndDate()) + 1;
        int daysElapsed = today.isBefore(goal.getStartDate())
                ? 0
                : (int) Math.min(daysTotal, ChronoUnit.DAYS.between(goal.getStartDate(), today) + 1);
        int daysLeft = today.isAfter(goal.getEndDate())
                ? 0
                : (int) ChronoUnit.DAYS.between(today, goal.getEndDate());

        LocalDate rangeEnd = today.isAfter(goal.getEndDate()) ? goal.getEndDate() : today;
        List<UserDailyStats> dailyStats = rangeEnd.isBefore(goal.getStartDate())
                ? List.of()
                : userDailyStatsRepository.findByUserIdAndStatDateBetween(goal.getUserId(), goal.getStartDate(), rangeEnd);

        int gamesDone = 0;
        BigDecimal weightedAccuracy = BigDecimal.ZERO;
        for (UserDailyStats day : dailyStats) {
            if (day == null) {
                continue;
            }
            int dayGames = day.getGameCount() == null ? 0 : day.getGameCount();
            gamesDone += dayGames;
            if (dayGames > 0 && day.getAvgAccuracy() != null) {
                weightedAccuracy = weightedAccuracy.add(day.getAvgAccuracy().multiply(BigDecimal.valueOf(dayGames)));
            }
        }
        BigDecimal accuracy = gamesDone > 0
                ? weightedAccuracy.divide(BigDecimal.valueOf(gamesDone), 1, RoundingMode.HALF_UP)
                : null;

        int targetGames = goal.getTargetGames() == null ? 0 : goal.getTargetGames();
        int progressPercent = targetGames > 0
                ? (int) Math.min(100, Math.floor(gamesDone * 100.0 / targetGames))
                : 0;
        boolean gamesAchieved = targetGames > 0 && gamesDone >= targetGames;
        Boolean accuracyAchieved = goal.getTargetAccuracy() == null
                ? null
                : accuracy != null && accuracy.compareTo(goal.getTargetAccuracy()) >= 0;
        boolean achieved = gamesAchieved && (accuracyAchieved == null || accuracyAchieved);

        return TrainingGoalView.builder()
                .goalId(goal.getGoalId())
                .periodType(goal.getPeriodType())
                .targetGames(targetGames)
                .targetAccuracy(goal.getTargetAccuracy())
                .startDate(goal.getStartDate())
                .endDate(goal.getEndDate())
                .status(goal.getStatus())
                .daysTotal(daysTotal)
                .daysElapsed(daysElapsed)
                .daysLeft(daysLeft)
                .gamesDone(gamesDone)
                .accuracy(accuracy)
                .gamesProgressPercent(progressPercent)
                .gamesAchieved(gamesAchieved)
                .accuracyAchieved(accuracyAchieved)
                .achieved(achieved)
                .build();
    }
}
