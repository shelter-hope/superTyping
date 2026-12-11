package com.typinggame.user.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Date;

/**
 * 训练目标实体（training_goal）：按自然周 / 自然月设置一个目标，
 * 同一用户同时只保留一条 ACTIVE，周期进度由 user_daily_stats 实时聚合，不落库。
 */
@Entity
@Table(name = "training_goal")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TrainingGoal {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_ARCHIVED = "ARCHIVED";
    public static final String PERIOD_WEEK = "WEEK";
    public static final String PERIOD_MONTH = "MONTH";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer goalId; // 训练目标ID
    private Integer userId; // 关联用户ID
    private String periodType; // 周期类型 WEEK / MONTH
    private Integer targetGames; // 周期目标对局数
    private BigDecimal targetAccuracy; // 周期目标准确率（%），NULL 表示不设
    private LocalDate startDate; // 周期开始日期
    private LocalDate endDate; // 周期结束日期
    private String status; // ACTIVE / ARCHIVED
    private Date createTime; // 创建时间
    private Date updateTime; // 更新时间
}
