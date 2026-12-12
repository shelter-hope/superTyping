package com.typinggame.ai.controller;
import io.swagger.v3.oas.annotations.tags.Tag;

import com.typinggame.ai.dto.AiUsageSummaryDTO;
import com.typinggame.ai.service.AiUsageQueryService;
import com.typinggame.ai.service.InternalAdminService;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 管理端内部 API（集群内 /internal/admin）；出站为 Map/DTO，网关对外 404。
 */
@Tag(name = "internal", description = "服务间内部接口（网关对 /internal/ 返回 404）")
@RestController
@RequestMapping("/api/v1/internal/admin")
public class InternalAdminController {
    private final InternalAdminService internalAdminService;
    private final AiUsageQueryService aiUsageQueryService;

    public InternalAdminController(InternalAdminService internalAdminService,
                                   AiUsageQueryService aiUsageQueryService) {
        this.internalAdminService = internalAdminService;
        this.aiUsageQueryService = aiUsageQueryService;
    }

    @GetMapping("/ai-conversations")
    public ResponseEntity<ResultMessage<Map<String, Object>>> conversations(@RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize,
                                                                            @RequestParam(required = false) Integer userId, @RequestParam(required = false) Integer aiRobotId) {
        return ResponseEntity.ok(ResultMessage.success(internalAdminService.getAiConversations(page, pageSize, userId, aiRobotId)));
    }

    @GetMapping("/ai-chat-messages")
    public ResponseEntity<ResultMessage<Map<String, Object>>> messages(@RequestParam Integer conversationId,
                                                                       @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int pageSize) {
        return ResponseEntity.ok(ResultMessage.success(internalAdminService.getAiChatMessages(page, pageSize, conversationId)));
    }

    /** AI 用量与成本：按自然日/供应商/模型聚合，供后台数据分析域只读查看。 */
    @GetMapping("/ai-usage")
    public ResponseEntity<ResultMessage<AiUsageSummaryDTO>> usage(@RequestParam(defaultValue = "7") int days) {
        return ResponseEntity.ok(ResultMessage.success(aiUsageQueryService.dailyUsage(days)));
    }
}
