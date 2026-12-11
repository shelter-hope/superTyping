package com.typinggame.user.controller;

import com.typinggame.user.dto.TrainingGoalRequestDTO;
import com.typinggame.user.dto.TrainingGoalView;
import com.typinggame.user.service.TrainingGoalService;
import com.typinggame.vo.ResultMessage;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 训练目标 HTTP 入口：只操作当前登录用户本人目标，进度由服务层按日统计聚合。
 */
@RestController
@RequestMapping("/api/v1/user/training-goals")
public class TrainingGoalController {

    private final TrainingGoalService trainingGoalService;

    public TrainingGoalController(TrainingGoalService trainingGoalService) {
        this.trainingGoalService = trainingGoalService;
    }

    /** 当前自然周 / 自然月的目标与进度；未设置或周期已结束时 data 为 null。 */
    @GetMapping("/current")
    public ResponseEntity<ResultMessage<TrainingGoalView>> getCurrentGoal() {
        return ResponseEntity.ok(ResultMessage.success(trainingGoalService.getCurrentGoal(getCurrentUserId())));
    }

    /** 设置 / 覆盖当前周期目标（幂等：同周期重复提交只更新目标值）。 */
    @PutMapping("/current")
    public ResponseEntity<ResultMessage<TrainingGoalView>> saveCurrentGoal(
            @Valid @RequestBody TrainingGoalRequestDTO request) {
        return ResponseEntity.ok(ResultMessage.success(trainingGoalService.saveCurrentGoal(getCurrentUserId(), request)));
    }

    private Integer getCurrentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !StringUtils.hasText(auth.getName())) {
            throw new IllegalStateException("未登录或无法获取用户ID");
        }
        return Integer.parseInt(auth.getName());
    }
}
