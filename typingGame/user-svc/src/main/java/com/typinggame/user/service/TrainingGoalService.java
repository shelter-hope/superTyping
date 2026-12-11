package com.typinggame.user.service;

import com.typinggame.user.dto.TrainingGoalRequestDTO;
import com.typinggame.user.dto.TrainingGoalView;

/**
 * 训练目标领域服务：目标按自然周 / 自然月维护，进度从日统计实时聚合。
 */
public interface TrainingGoalService {

    /** 当前周期内的生效目标与进度；未设置或周期已结束时返回 null。 */
    TrainingGoalView getCurrentGoal(Integer userId);

    /** 设置 / 覆盖当前自然周或自然月的目标，并归档该用户此前的生效目标。 */
    TrainingGoalView saveCurrentGoal(Integer userId, TrainingGoalRequestDTO request);
}
