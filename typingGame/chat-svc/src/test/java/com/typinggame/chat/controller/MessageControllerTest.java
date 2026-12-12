package com.typinggame.chat.controller;

import com.typinggame.chat.service.ChatAttachmentService;
import com.typinggame.chat.service.MessageService;
import com.typinggame.chat.service.application.ConversationSettingService;
import com.typinggame.chat.service.application.ForwardService;
import com.typinggame.chat.service.application.MessageSearchService;
import com.typinggame.chat.support.im.WsTicketService;
import com.typinggame.dto.message.ChatAttachmentDTO;
import com.typinggame.dto.message.MessageDTO;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 消息 API 入参解析与出站装配：单聊/群聊分支、@名单过滤、附件 inline/attachment 下载头、
 * 认证上下文取 userId、票据签发缺失令牌拒绝。
 */
class MessageControllerTest {

    private MessageService messageService;
    private WsTicketService wsTicketService;
    private ChatAttachmentService chatAttachmentService;
    private ForwardService forwardService;
    private MessageSearchService messageSearchService;
    private ConversationSettingService conversationSettingService;
    private MessageController controller;

    @BeforeEach
    void setUp() {
        messageService = mock(MessageService.class);
        wsTicketService = mock(WsTicketService.class);
        chatAttachmentService = mock(ChatAttachmentService.class);
        forwardService = mock(ForwardService.class);
        messageSearchService = mock(MessageSearchService.class);
        conversationSettingService = mock(ConversationSettingService.class);
        controller = new MessageController();
        ReflectionTestUtils.setField(controller, "messageService", messageService);
        ReflectionTestUtils.setField(controller, "wsTicketService", wsTicketService);
        ReflectionTestUtils.setField(controller, "chatAttachmentService", chatAttachmentService);
        ReflectionTestUtils.setField(controller, "forwardService", forwardService);
        ReflectionTestUtils.setField(controller, "messageSearchService", messageSearchService);
        ReflectionTestUtils.setField(controller, "conversationSettingService", conversationSettingService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("7", null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getConversationsUsesAuthenticatedUser() {
        MessageDTO dto = new MessageDTO();
        when(messageService.getConversations(7)).thenReturn(List.of(dto));

        ResponseEntity<ResultMessage<List<MessageDTO>>> response = controller.getConversations();

        assertEquals(List.of(dto), response.getBody().getData());
    }

    @Test
    void getMessagesChoosesCursorWhenBeforeIdOrNoOffset() {
        when(messageService.getMessagesBefore(7, 2, 5, 20)).thenReturn(List.of());

        controller.getMessages(2, null, 5, 20);
        verify(messageService).getMessagesBefore(7, 2, 5, 20);

        controller.getMessages(2, 3, null, 20);
        verify(messageService).getMessages(7, 2, 3);
    }

    @Test
    void getConversationMessagesAndBeforeDelegate() {
        controller.getConversationMessages(10, 1, 15);
        verify(messageService).getConversationMessages(7, 10, 1, 15);

        controller.getConversationMessagesBefore(10, null, 20);
        verify(messageService).getConversationMessagesBefore(7, 10, null, 20);
    }

    @Test
    void uploadAttachmentPassesKind() {
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[]{1});
        when(chatAttachmentService.store(7, file, 5)).thenReturn(new ChatAttachmentDTO());

        controller.uploadAttachment(file, 5);
        verify(chatAttachmentService).store(7, file, 5);
    }

    @Test
    void downloadAttachmentUsesInlineForImages() {
        ChatAttachmentDTO meta = attachmentMeta(5, 10L);
        Path path = Path.of("target/test-attachment.png");
        when(chatAttachmentService.loadFor(7, 3)).thenReturn(new ChatAttachmentService.Download(meta, path));

        ResponseEntity<org.springframework.core.io.FileSystemResource> response = controller.downloadAttachment(3);

        assertTrue(response.getHeaders().getContentDisposition().isInline());
        assertEquals("image/png", response.getHeaders().getContentType().toString());
        assertEquals(10L, response.getHeaders().getContentLength());
    }

    @Test
    void downloadAttachmentUsesAttachmentDispositionAndZeroLength() {
        ChatAttachmentDTO meta = attachmentMeta(6, null);
        when(chatAttachmentService.loadFor(7, 3)).thenReturn(
                new ChatAttachmentService.Download(meta, Path.of("target/test-attachment.bin")));

        ResponseEntity<org.springframework.core.io.FileSystemResource> response = controller.downloadAttachment(3);

        assertFalse(response.getHeaders().getContentDisposition().isInline());
        assertEquals(0L, response.getHeaders().getContentLength());
    }

    @Test
    void sendMessageRoutesGroupWithFilteredMentions() {
        controller.sendMessage(Map.of(
                "groupId", 10,
                "content", "hi",
                "type", "text",
                "mentionUserIds", List.of(1, "x", 2),
                "mentionAll", true));

        verify(messageService).sendGroupMessage(7, 10, "hi", "text", null, null, List.of(1, 2), true);
    }

    @Test
    void sendMessageRoutesSingleChatWithDefaults() {
        controller.sendMessage(Map.of("receiverId", 2, "content", "hi"));

        verify(messageService).sendMessage(7, 2, "hi", "text", null, null);
    }

    @Test
    void sendMessageIgnoresNonPositiveIds() {
        controller.sendMessage(Map.of("groupId", 0, "receiverId", 2, "content", "hi", "quoteMessageId", 0));

        verify(messageService).sendMessage(7, 2, "hi", "text", null, null);
    }

    @Test
    void forwardSearchAroundAndMuteDelegate() {
        controller.forward(Map.of("messageId", 1, "targetUserId", 2));
        verify(forwardService).forward(7, 1, 2, null);

        controller.search("kw", 5);
        verify(messageSearchService).search(7, "kw", 5);

        controller.around(10, 20, 3, 4);
        verify(messageSearchService).around(7, 10, 20, 3, 4);

        controller.setConversationMute(10, Map.of("mute", true));
        verify(conversationSettingService).setMute(7, 10, true);
    }

    @Test
    void readAndDeleteEndpointsDelegate() {
        controller.markConversationRead(10);
        verify(messageService).markConversationRead(7, 10);

        controller.markMessagesAsRead();
        verify(messageService).markAllAsRead(7);

        controller.markAsReadByFriend(2);
        verify(messageService).markAsReadByFriend(7, 2);

        when(messageService.markMessageAsRead(7, 5)).thenReturn(true);
        assertTrue(controller.markMessageAsRead(5).getBody().getData());

        when(messageService.deleteMessage(7, 5)).thenReturn(false);
        assertFalse(controller.deleteMessage(5).getBody().getData());

        when(messageService.getUnreadCount(7)).thenReturn(3);
        assertEquals(3, controller.getUnreadCount().getBody().getData());
    }

    @Test
    void systemAndNotificationEndpointsDelegate() {
        controller.getSystemMessages();
        verify(messageService).getSystemMessages(7);

        when(messageService.markNotificationAsRead(7, 8)).thenReturn(true);
        assertTrue(controller.markNotificationAsRead(8).getBody().getData());

        when(messageService.markAllSystemMessagesAsRead(7)).thenReturn(4);
        assertEquals(4, controller.markAllSystemMessagesAsRead().getBody().getData());
    }

    @Test
    void recallDelegates() {
        controller.recall(3);
        verify(messageService).recall(7, 3);
    }

    @Test
    void wsTicketRequiresBearerToken() {
        assertThrows(IllegalArgumentException.class,
                () -> controller.wsTicket(new MockHttpServletRequest()));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer access-token");
        when(wsTicketService.issue("access-token", 7)).thenReturn("t-1");

        assertEquals("t-1", controller.wsTicket(request).getBody().getData().get("ticket"));
    }

    private static ChatAttachmentDTO attachmentMeta(int kind, Long size) {
        ChatAttachmentDTO meta = new ChatAttachmentDTO();
        meta.setKind(kind);
        meta.setOriginalName("a.png");
        meta.setMediaType("image/png");
        meta.setSizeBytes(size);
        return meta;
    }
}
