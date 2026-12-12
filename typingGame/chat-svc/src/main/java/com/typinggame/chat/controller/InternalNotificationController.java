package com.typinggame.chat.controller;

import com.typinggame.chat.service.notification.NotificationService;
import com.typinggame.dto.notification.NotificationPublishDTO;
import com.typinggame.vo.ResultMessage;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 通知平台服务间发布入口（/api/v1/internal/notifications）：好友、游戏、任务等业务事件
 * 通过它写入统一通知中心。仅服务间调用，网关对含 /internal/ 的路径统一 404。
 */
@Tag(name = "internal", description = "服务间内部接口（网关对 /internal/ 返回 404）")
@RestController
@RequestMapping("/api/v1/internal/notifications")
public class InternalNotificationController {

    private final NotificationService notificationService;

    public InternalNotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @PostMapping
    public ResponseEntity<ResultMessage<Map<String, Object>>> publish(@RequestBody NotificationPublishDTO request) {
        int count = notificationService.publishToUsers(request);
        return ResponseEntity.ok(ResultMessage.success(Map.of("count", count)));
    }
}
