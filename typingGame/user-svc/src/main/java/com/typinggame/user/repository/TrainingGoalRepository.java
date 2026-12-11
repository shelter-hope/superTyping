package com.typinggame.user.repository;

import com.typinggame.user.entity.TrainingGoal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface TrainingGoalRepository extends JpaRepository<TrainingGoal, Integer> {

    /** 取当前仍在周期内的生效目标（同一用户只应有一条，按 ID 倒序兜底取最新）。 */
    Optional<TrainingGoal> findTopByUserIdAndStatusAndStartDateLessThanEqualAndEndDateGreaterThanEqualOrderByGoalIdDesc(
            Integer userId, String status, LocalDate startDate, LocalDate endDate);

    Optional<TrainingGoal> findByUserIdAndPeriodTypeAndStartDate(Integer userId, String periodType, LocalDate startDate);

    List<TrainingGoal> findByUserIdAndStatus(Integer userId, String status);

    /** 账号注销：清理该用户全部训练目标（含已归档）。 */
    void deleteByUserId(Integer userId);
}
