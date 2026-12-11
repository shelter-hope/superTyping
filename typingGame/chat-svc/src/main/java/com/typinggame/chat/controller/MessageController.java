package com.typinggame.chat.controller;

import com.typinggame.chat.service.im.MessagePolicy;
import com.typinggame.chat.support.im.WsTicketService;
import com.typinggame.chat.service.ChatAttachmentService;
import com.typinggame.chat.service.MessageService;
import com.typinggame.chat.service.application.ConversationSettingService;
import com.typinggame.chat.service.application.ForwardService;
import com.typinggame.chat.service.application.MessageSearchService;
import com.typinggame.dto.message.ChatAttachmentDTO;
import com.typinggame.dto.message.MessageDTO;
import com.typinggame.vo.ResultMessage;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * 好友消息与附件公开 API；出站为 MessageDTO / ChatAttachmentDTO，不暴露 JPA 实体。
 */
@RestController
@RequestMapping("/api/v1/messages")
public class MessageController {

    @Autowired
    private MessageService messageService;

    @Autowired
    private WsTicketService wsTicketService;

    @Autowired
    private ChatAttachmentService chatAttachmentService;

    @Autowired
    private ForwardService forwardService;

    @Autowired
    private MessageSearchService messageSearchService;

    @Autowired
    private ConversationSettingService conversationSettingService;

    @GetMapping("/conversations")
    public ResponseEntity<ResultMessage<List<MessageDTO>>> getConversations() {
        Integer userId = getCurrentUserId();
        List<MessageDTO> conversations = messageService.getConversations(userId);
        return ResponseEntity.ok(ResultMessage.success(conversations));
    }

    @GetMapping
    public ResponseEntity<ResultMessage<List<MessageDTO>>> getMessages(
            @RequestParam(name = "friendId") Integer friendId,
            @RequestParam(name = "offset", required = false) Integer offset,
            @RequestParam(name = "beforeId", required = false) Integer beforeId,
            @RequestParam(name = "limit", defaultValue = "20") int limit) {
        Integer userId = getCurrentUserId();
        List<MessageDTO> messages = beforeId != null || offset == null
                ? messageService.getMessagesBefore(userId, friendId, beforeId, limit)
                : messageService.getMessages(userId, friendId, offset);
        return ResponseEntity.ok(ResultMessage.success(messages));
    }

    /**
     * @deprecated 票据签发已迁 auth-svc（Phase 2.3）：改用 {@code POST /api/v1/auth/tickets/ws}，
     * 本端点仅作 compat 保留，消费契约（Redis im:ticket:<uuid>、TTL 30s、一次性）不受影响。
     */
    @Deprecated
    @PostMapping("/ws-ticket")
    public ResponseEntity<ResultMessage<Map<String, String>>> wsTicket(jakarta.servlet.http.HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new IllegalArgumentException("缺少访问令牌");
        }
        String ticket = wsTicketService.issue(header.substring(7), getCurrentUserId());
        return ResponseEntity.ok(ResultMessage.success(Map.of("ticket", ticket)));
    }

    @GetMapping("/conversation/{conversationId}")
    public ResponseEntity<ResultMessage<List<MessageDTO>>> getConversationMessages(
            @PathVariable Integer conversationId,
            @RequestParam(name = "page", defaultValue = "0") Integer page,
            @RequestParam(name = "size", defaultValue = "20") Integer size) {
        Integer userId = getCurrentUserId();
        List<MessageDTO> messages = messageService.getConversationMessages(userId, conversationId, page, size);
        return ResponseEntity.ok(ResultMessage.success(messages));
    }

    @PostMapping(value = "/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResultMessage<ChatAttachmentDTO>> uploadAttachment(
            @RequestParam("file") MultipartFile file,
            @RequestParam(name = "kind", required = false) Integer kind) {
        // kind 缺省按扩展名自动分类；7=语音条、8=自定义表情包走定向校验
        return ResponseEntity.ok(ResultMessage.success(chatAttachmentService.store(getCurrentUserId(), file, kind)));
    }

    /** 下载附件；图片 inline、其它 attachment；鉴权与 ACL 由 ChatAttachmentService 判定。 */
    @GetMapping("/attachments/{id}")
    public ResponseEntity<FileSystemResource> downloadAttachment(@PathVariable("id") Integer id) {
        ChatAttachmentService.Download download = chatAttachmentService.loadFor(getCurrentUserId(), id);
        var meta = download.meta();
        boolean inline = meta.getKind() != null && meta.getKind() == MessagePolicy.TYPE_IMAGE;
        ContentDisposition disposition = ContentDisposition.builder(inline ? "inline" : "attachment")
                .filename(meta.getOriginalName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(meta.getMediaType()))
                .contentLength(meta.getSizeBytes() == null ? 0 : meta.getSizeBytes())
                .body(new FileSystemResource(download.path()));
    }

    @PostMapping("/{messageId}/recall")
    public ResponseEntity<ResultMessage<MessageDTO>> recall(@PathVariable("messageId") Integer messageId) {
        return ResponseEntity.ok(ResultMessage.success(messageService.recall(getCurrentUserId(), messageId)));
    }

    /** 发送消息：groupId 与 receiverId 二选一；群消息可带 @提及名单；quoteMessageId 为引用回复目标。 */
    @PostMapping
    public ResponseEntity<ResultMessage<MessageDTO>> sendMessage(@RequestBody Map<String, Object> body) {
        Integer senderId = getCurrentUserId();
        Integer groupId = body.get("groupId") instanceof Number number && number.intValue() > 0
                ? number.intValue() : null;
        String content = body.get("content") == null ? null : String.valueOf(body.get("content"));
        String type = body.get("type") == null ? "text" : String.valueOf(body.get("type"));
        String clientMsgId = body.get("clientMsgId") == null ? null : String.valueOf(body.get("clientMsgId"));
        Integer quoteMessageId = body.get("quoteMessageId") instanceof Number number && number.intValue() > 0
                ? number.intValue() : null;
        MessageDTO message;
        if (groupId != null) {
            message = messageService.sendGroupMessage(senderId, groupId, content, type, clientMsgId, quoteMessageId,
                    parseIds(body.get("mentionUserIds")), Boolean.TRUE.equals(body.get("mentionAll")));
        } else {
            Integer receiverId = body.get("receiverId") instanceof Number number ? number.intValue() : null;
            message = messageService.sendMessage(senderId, receiverId, content, type, clientMsgId, quoteMessageId);
        }
        return ResponseEntity.ok(ResultMessage.success(message));
    }

    /** 转发消息：messageId 为源消息，targetUserId / targetGroupId 二选一。 */
    @PostMapping("/forward")
    public ResponseEntity<ResultMessage<MessageDTO>> forward(@RequestBody Map<String, Object> body) {
        Integer userId = getCurrentUserId();
        Integer messageId = body.get("messageId") instanceof Number number ? number.intValue() : null;
        Integer targetUserId = body.get("targetUserId") instanceof Number number ? number.intValue() : null;
        Integer targetGroupId = body.get("targetGroupId") instanceof Number number ? number.intValue() : null;
        return ResponseEntity.ok(ResultMessage.success(forwardService.forward(userId, messageId, targetUserId, targetGroupId)));
    }

    /** 全局搜索本人会话内的消息（已撤回不参与匹配），按时间倒序。 */
    @GetMapping("/search")
    public ResponseEntity<ResultMessage<List<MessageDTO>>> search(
            @RequestParam(name = "keyword") String keyword,
            @RequestParam(name = "limit", required = false) Integer limit) {
        return ResponseEntity.ok(ResultMessage.success(messageSearchService.search(getCurrentUserId(), keyword, limit)));
    }

    /** 消息定位：以锚点消息为中心返回前后上下文窗口（正序），供搜索结果滚动定位。 */
    @GetMapping("/conversation/{conversationId}/around")
    public ResponseEntity<ResultMessage<List<MessageDTO>>> around(
            @PathVariable Integer conversationId,
            @RequestParam(name = "messageId") Integer messageId,
            @RequestParam(name = "before", required = false) Integer before,
            @RequestParam(name = "after", required = false) Integer after) {
        return ResponseEntity.ok(ResultMessage.success(
                messageSearchService.around(getCurrentUserId(), conversationId, messageId, before, after)));
    }

    /** 会话免打扰开关（单聊/群聊通用），不影响服务端未读计数。 */
    @PatchMapping("/conversation/{conversationId}/mute")
    public ResponseEntity<ResultMessage<Boolean>> setConversationMute(
            @PathVariable Integer conversationId,
            @RequestBody Map<String, Object> body) {
        boolean mute = Boolean.TRUE.equals(body.get("mute"));
        return ResponseEntity.ok(
                ResultMessage.success(conversationSettingService.setMute(getCurrentUserId(), conversationId, mute)));
    }

    /** 会话游标历史（单聊/群聊通用）；beforeId 缺省返回最新一页。 */
    @GetMapping("/conversation/{conversationId}/before")
    public ResponseEntity<ResultMessage<List<MessageDTO>>> getConversationMessagesBefore(
            @PathVariable Integer conversationId,
            @RequestParam(name = "beforeId", required = false) Integer beforeId,
            @RequestParam(name = "limit", defaultValue = "20") int limit) {
        return ResponseEntity.ok(ResultMessage.success(
                messageService.getConversationMessagesBefore(getCurrentUserId(), conversationId, beforeId, limit)));
    }

    /** 整会话已读（单聊/群聊通用），清除未读与 @我 红点。 */
    @PostMapping("/conversation/{conversationId}/read")
    public ResponseEntity<ResultMessage<Boolean>> markConversationRead(@PathVariable Integer conversationId) {
        messageService.markConversationRead(getCurrentUserId(), conversationId);
        return ResponseEntity.ok(ResultMessage.success(true));
    }

    @PostMapping("/read")
    public ResponseEntity<ResultMessage<Boolean>> markMessagesAsRead() {
        Integer userId = getCurrentUserId();
        messageService.markAllAsRead(userId);
        return ResponseEntity.ok(ResultMessage.success(true));
    }

    @PostMapping("/read-by-friend")
    public ResponseEntity<ResultMessage<Boolean>> markAsReadByFriend(@RequestParam(name = "friendId") Integer friendId) {
        Integer userId = getCurrentUserId();
        messageService.markAsReadByFriend(userId, friendId);
        return ResponseEntity.ok(ResultMessage.success(true));
    }

    @PatchMapping("/{messageId}/read")
    public ResponseEntity<ResultMessage<Boolean>> markMessageAsRead(@PathVariable Integer messageId) {
        boolean result = messageService.markMessageAsRead(getCurrentUserId(), messageId);
        return ResponseEntity.ok(ResultMessage.success(result));
    }

    @DeleteMapping("/{messageId}")
    public ResponseEntity<ResultMessage<Boolean>> deleteMessage(@PathVariable Integer messageId) {
        boolean result = messageService.deleteMessage(getCurrentUserId(), messageId);
        return ResponseEntity.ok(ResultMessage.success(result));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<ResultMessage<Integer>> getUnreadCount() {
        Integer userId = getCurrentUserId();
        Integer unreadCount = messageService.getUnreadCount(userId);
        return ResponseEntity.ok(ResultMessage.success(unreadCount));
    }

    @GetMapping("/system")
    public ResponseEntity<ResultMessage<List<MessageDTO>>> getSystemMessages() {
        Integer userId = getCurrentUserId();
        List<MessageDTO> messages = messageService.getSystemMessages(userId);
        return ResponseEntity.ok(ResultMessage.success(messages));
    }

    @PatchMapping("/notifications/{notificationId}/read")
    public ResponseEntity<ResultMessage<Boolean>> markNotificationAsRead(@PathVariable Integer notificationId) {
        boolean result = messageService.markNotificationAsRead(getCurrentUserId(), notificationId);
        return ResponseEntity.ok(ResultMessage.success(result));
    }

    /** 系统消息全部已读（通知表 + 自发自收系统私信），返回实际置读条数。 */
    @PostMapping("/system/read-all")
    public ResponseEntity<ResultMessage<Integer>> markAllSystemMessagesAsRead() {
        return ResponseEntity.ok(ResultMessage.success(
                messageService.markAllSystemMessagesAsRead(getCurrentUserId())));
    }

    /** @提及名单 JSON 数组转整数ID列表，非法项忽略，交由服务层归一。 */
    private static List<Integer> parseIds(Object raw) {
        if (!(raw instanceof List<?> list)) {
            return List.of();
        }
        return list.stream()
                .filter(item -> item instanceof Number)
                .map(item -> ((Number) item).intValue())
                .toList();
    }

    private Integer getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return Integer.parseInt(authentication.getName());
    }
}
