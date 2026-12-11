-- =============================================================================
-- user-svc / typing_game_user V3：训练目标（training_goal）
--
-- 目标按自然周（周一至周日）或自然月设置；一个用户同一时间只保留一个 ACTIVE 目标，
-- 进度不落库，读取时按 user_daily_stats 在周期内聚合（见 TrainingGoalServiceImpl），
-- 避免新增一份会与日统计漂移的冗余进度数据。
--
-- 兼容性：只新增表，不影响存量数据与服务启动。
-- 回滚：见 deploy/migrations/003-training-goal-down.sql
-- =============================================================================

CREATE TABLE training_goal (
    goal_id INT PRIMARY KEY AUTO_INCREMENT COMMENT '训练目标ID',
    user_id INT NOT NULL COMMENT '关联用户ID',
    period_type VARCHAR(10) NOT NULL COMMENT '周期类型 WEEK-自然周 MONTH-自然月',
    target_games INT NOT NULL DEFAULT 0 COMMENT '周期目标对局数',
    target_accuracy DECIMAL(5,2) NULL COMMENT '周期目标准确率（%），NULL 表示不设准确率目标',
    start_date DATE NOT NULL COMMENT '周期开始日期',
    end_date DATE NOT NULL COMMENT '周期结束日期',
    status VARCHAR(10) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态 ACTIVE-生效 ARCHIVED-已归档',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    UNIQUE KEY uk_training_goal_user_period (user_id, period_type, start_date),
    KEY idx_training_goal_user_status (user_id, status),
    CONSTRAINT fk_training_goal_user FOREIGN KEY (user_id) REFERENCES user_info(user_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户训练目标表';
