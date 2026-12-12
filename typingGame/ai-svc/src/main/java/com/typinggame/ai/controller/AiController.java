package com.typinggame.ai.controller;

import com.typinggame.ai.dto.AiChatMessageItemDTO;
import com.typinggame.ai.dto.AiConversationItemDTO;
import com.typinggame.ai.service.AiChatService;
import com.typinggame.ai.service.AiConversationQueryService;
import com.typinggame.ai.service.AiService;
import com.typinggame.ai.support.quota.AiQuotaGuard;
import com.typinggame.dto.ai.AiChatRequestDTO;
import com.typinggame.dto.ai.AiChatResponseDTO;
import com.typinggame.dto.ai.AiQuotaDTO;
import com.typinggame.dto.ai.AiTrainingSummaryDTO;
import com.typinggame.dto.common.PageResponse;
import com.typinggame.vo.ResultMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

/**
 * AI 助手公开 API：训练摘要、会话聊天与会话/历史消息查询。
 * 需登录；聊天副作用写 ai 会话/消息表，LLM 经 LlmWorkflowClient；查询端点只读。
 */
@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

    @Autowired
    private AiService aiService;
    @Autowired
    private AiChatService aiChatService;
    @Autowired
    private AiConversationQueryService aiConversationQueryService;
    @Autowired
    private AiQuotaGuard aiQuotaGuard;

    /** 今日配额快照：limit<=0 表示不限制，remaining=-1；Redis 故障时返回零值不阻断前端。 */
    @GetMapping("/quota")
    public ResponseEntity<ResultMessage<AiQuotaDTO>> getQuota() {
        return ResponseEntity.ok(ResultMessage.success(aiQuotaGuard.snapshot(getCurrentUserId())));
    }

    @GetMapping("/training-summary")
    public ResponseEntity<ResultMessage<AiTrainingSummaryDTO>> getTrainingSummary() {
        Integer userId = getCurrentUserId();
        return ResponseEntity.ok(ResultMessage.success(aiService.getTrainingSummary(userId)));
    }

    @PostMapping("/chat")
    public ResponseEntity<ResultMessage<AiChatResponseDTO>> chat(@RequestBody AiChatRequestDTO request) {
        Integer userId = getCurrentUserId();
        return ResponseEntity.ok(ResultMessage.success(aiChatService.chat(userId, request)));
    }

    /** 会话分页列表（AI 聊天应用左侧栏数据源）：置顶优先、最近消息倒序；page 从 1 起。 */
    @GetMapping("/conversations")
    public ResponseEntity<ResultMessage<PageResponse<AiConversationItemDTO>>> listConversations(
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "pageSize", defaultValue = "20") int pageSize) {
        Integer userId = getCurrentUserId();
        return ResponseEntity.ok(ResultMessage.success(aiConversationQueryService.listConversations(userId, page, pageSize)));
    }

    /** 删除本人会话及历史消息（隐私权利）：非本人或不存在返回 404，成功后列表需重新拉取。 */
    @DeleteMapping("/conversations/{conversationId}")
    public ResponseEntity<ResultMessage<Boolean>> deleteConversation(
            @PathVariable(name = "conversationId") Integer conversationId) {
        aiChatService.deleteConversation(getCurrentUserId(), conversationId);
        return ResponseEntity.ok(ResultMessage.success(true));
    }

    /** 会话历史消息分页（进入会话时加载）：最近消息倒序返回，前端反转为正序时间流。 */
    @GetMapping("/conversations/{conversationId}/messages")
    public ResponseEntity<ResultMessage<PageResponse<AiChatMessageItemDTO>>> listConversationMessages(
            @PathVariable(name = "conversationId") Integer conversationId,
            @RequestParam(name = "page", defaultValue = "1") int page,
            @RequestParam(name = "pageSize", defaultValue = "50") int pageSize) {
        Integer userId = getCurrentUserId();
        return ResponseEntity.ok(ResultMessage.success(
                aiConversationQueryService.listMessages(userId, conversationId, page, pageSize)));
    }

    private Integer getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return Integer.parseInt(authentication.getName());
    }
}