package com.typinggame.chat.service.application;

import com.typinggame.chat.entity.ChatAttachment;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.service.ChatAttachmentService;
import com.typinggame.chat.service.friends.CanMessageGuard;
import com.typinggame.chat.service.im.ImEventBus;
import com.typinggame.dto.message.MessageDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 消息落库契约：clientMsgId 幂等、好友/发言权断言、双写会话视图、群每成员一行、
 * 引用快照与 @ 名单归一、seq 撞号整体重试。
 */
class SendMessageServiceTest {

    private FriendChatMessageRepository repository;
    private CanMessageGuard canMessageGuard;
    private ChatAttachmentService chatAttachmentService;
    private ConversationSupport conversationSupport;
    private MessageDtoMapper messageDtoMapper;
    private ImEventBus imEventBus;
    private GroupService groupService;
    private TransactionTemplate transactionTemplate;
    private SendMessageService service;

    @BeforeEach
    void setUp() {
        repository = mock(FriendChatMessageRepository.class);
        canMessageGuard = mock(CanMessageGuard.class);
        chatAttachmentService = mock(ChatAttachmentService.class);
        conversationSupport = mock(ConversationSupport.class);
        messageDtoMapper = mock(MessageDtoMapper.class);
        imEventBus = mock(ImEventBus.class);
        groupService = mock(GroupService.class);
        transactionTemplate = mock(TransactionTemplate.class);
        service = new SendMessageService(repository, canMessageGuard, chatAttachmentService,
                conversationSupport, messageDtoMapper, imEventBus, groupService, transactionTemplate);
        runCallbackInline();
        // save 模拟自增主键，便于断言会话预览与 DTO 映射
        AtomicInteger ids = new AtomicInteger();
        when(repository.save(any(FriendChatMessage.class))).thenAnswer(invocation -> {
            FriendChatMessage row = invocation.getArgument(0);
            row.setId(ids.incrementAndGet());
            return row;
        });
        when(messageDtoMapper.toDto(any(FriendChatMessage.class))).thenAnswer(invocation -> {
            FriendChatMessage row = invocation.getArgument(0);
            MessageDTO dto = new MessageDTO();
            dto.setId(row.getId());
            dto.setConversationId(row.getConversationId());
            dto.setSenderId(row.getSenderId());
            dto.setReceiverId(row.getReceiverId());
            dto.setContent(row.getMessageContent());
            dto.setServerSeq(row.getServerSeq());
            return dto;
        });
    }

    private void runCallbackInline() {
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            // 重设桩时 Matcher 传入 null，直接返回避免在记录阶段执行回调
            return callback == null ? null : callback.doInTransaction(mock(TransactionStatus.class));
        });
    }

    @Test
    void sendWritesBothConversationViewsAndPushesEvents() {
        stubConversation(1, 2, 10);
        stubConversation(2, 1, 20);
        when(repository.maxServerSeq(10)).thenReturn(4);
        when(repository.maxServerSeq(20)).thenReturn(7);

        MessageDTO result = service.send(1, 2, "hello", "text", null, null, () -> 3);

        assertNotNull(result);
        assertEquals(10, result.getConversationId());
        assertEquals("hello", result.getContent());
        ArgumentCaptor<FriendChatMessage> rows = ArgumentCaptor.forClass(FriendChatMessage.class);
        verify(repository, times(2)).save(rows.capture());
        FriendChatMessage senderRow = rows.getAllValues().get(0);
        FriendChatMessage receiverRow = rows.getAllValues().get(1);
        assertEquals(10, senderRow.getConversationId());
        assertEquals(20, receiverRow.getConversationId());
        assertEquals(5, senderRow.getServerSeq());
        assertEquals(8, receiverRow.getServerSeq());
        assertEquals(Integer.valueOf(0), senderRow.getReadStatus());
        verify(conversationSupport, times(2)).updateLastMessage(any(UserConversation.class), eq(senderRow));
        verify(imEventBus).pushMessage(eq(2), any(MessageDTO.class));
        verify(imEventBus).pushMessage(eq(1), any(MessageDTO.class));
        verify(imEventBus).pushUnread(2, 3);
    }

    @Test
    void sendReturnsExistingMessageForDuplicateClientMsgId() {
        FriendChatMessage existing = message(99, 10);
        when(repository.findFirstBySenderIdAndClientMsgId(1, "cid-1")).thenReturn(Optional.of(existing));

        MessageDTO result = service.send(1, 2, "hello", "text", "cid-1", null, () -> 0);

        assertEquals(99, result.getId());
        verify(repository, never()).save(any(FriendChatMessage.class));
        verifyNoInteractions(canMessageGuard);
    }

    @Test
    void sendRejectsNonFriend() {
        org.mockito.Mockito.doThrow(new IllegalArgumentException("只能给好友发消息"))
                .when(canMessageGuard).assertCanMessage(1, 2);

        assertThrows(IllegalArgumentException.class,
                () -> service.send(1, 2, "hello", "text", null, null, () -> 0));
        verify(repository, never()).save(any(FriendChatMessage.class));
    }

    @Test
    void sendStoresAttachmentIdAsContent() {
        stubConversation(1, 2, 10);
        stubConversation(2, 1, 20);
        ChatAttachment attachment = new ChatAttachment();
        attachment.setId(42);
        when(chatAttachmentService.requireForSend(1, "cid-image", 5)).thenReturn(attachment);

        service.send(1, 2, "cid-image", "image", null, null, () -> 0);

        ArgumentCaptor<FriendChatMessage> rows = ArgumentCaptor.forClass(FriendChatMessage.class);
        verify(repository, times(2)).save(rows.capture());
        assertEquals("42", rows.getAllValues().get(0).getMessageContent());
        assertEquals(5, rows.getAllValues().get(0).getMessageType());
    }

    @Test
    void sendWithQuoteOwnedByEitherPartyStoresSnapshot() {
        stubConversation(1, 2, 10);
        stubConversation(2, 1, 20);
        FriendChatMessage quoted = message(9, 10);
        quoted.setSenderId(2);
        quoted.setReceiverId(1);
        quoted.setMessageContent("quoted text");
        when(repository.findById(9)).thenReturn(Optional.of(quoted));

        service.send(1, 2, "reply", "text", null, 9, () -> 0);

        ArgumentCaptor<FriendChatMessage> rows = ArgumentCaptor.forClass(FriendChatMessage.class);
        verify(repository, times(2)).save(rows.capture());
        assertEquals(9, rows.getAllValues().get(0).getQuoteMessageId());
        assertEquals("quoted text", rows.getAllValues().get(0).getQuotePreview());
    }

    @Test
    void sendRejectsQuoteFromUnrelatedConversation() {
        FriendChatMessage quoted = message(9, 30);
        quoted.setSenderId(5);
        quoted.setReceiverId(6);
        when(repository.findById(9)).thenReturn(Optional.of(quoted));

        assertThrows(IllegalArgumentException.class,
                () -> service.send(1, 2, "reply", "text", null, 9, () -> 0));
    }

    @Test
    void sendRejectsMissingQuote() {
        when(repository.findById(9)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class,
                () -> service.send(1, 2, "reply", "text", null, 9, () -> 0));
    }

    @Test
    void sendRetriesAfterSequenceConflict() {
        stubConversation(1, 2, 10);
        stubConversation(2, 1, 20);
        DataIntegrityViolationException conflict = new DataIntegrityViolationException("dup");
        when(transactionTemplate.execute(any()))
                .thenThrow(conflict)
                .thenAnswer(invocation -> {
                    TransactionCallback<?> callback = invocation.getArgument(0);
                    return callback.doInTransaction(mock(TransactionStatus.class));
                });

        MessageDTO result = service.send(1, 2, "hello", "text", null, null, () -> 0);

        assertNotNull(result);
        verify(transactionTemplate, times(2)).execute(any());
    }

    @Test
    void sendThrowsAfterSequenceConflictRetriesExhausted() {
        DataIntegrityViolationException conflict = new DataIntegrityViolationException("dup");
        when(transactionTemplate.execute(any())).thenThrow(conflict);

        DataIntegrityViolationException thrown = assertThrows(DataIntegrityViolationException.class,
                () -> service.send(1, 2, "hello", "text", null, null, () -> 0));

        assertSame(conflict, thrown);
        verify(transactionTemplate, times(4)).execute(any());
    }

    @Test
    void sendGroupMessageWritesRowPerMemberAndReturnsSenderView() {
        Set<Integer> members = new LinkedHashSet<>(List.of(1, 2));
        when(groupService.memberIds(10)).thenReturn(members);
        when(conversationSupport.getOrCreateGroup(1, 10)).thenReturn(conversation(100, 1));
        when(conversationSupport.getOrCreateGroup(2, 10)).thenReturn(conversation(101, 2));

        MessageDTO result = service.sendGroupMessage(1, 10, "hi all", "text", null, null,
                List.of(2, 3), true, userId -> userId * 10);

        assertEquals(100, result.getConversationId());
        ArgumentCaptor<FriendChatMessage> rows = ArgumentCaptor.forClass(FriendChatMessage.class);
        verify(repository, times(2)).save(rows.capture());
        FriendChatMessage firstRow = rows.getAllValues().get(0);
        assertEquals(0, firstRow.getReceiverId());
        assertEquals(10, firstRow.getGroupId());
        assertEquals("all,2,3", firstRow.getMentionUserIds());
        verify(imEventBus).pushMessage(eq(1), any(MessageDTO.class));
        verify(imEventBus).pushMessage(eq(2), any(MessageDTO.class));
        verify(imEventBus).pushUnread(1, 10);
        verify(imEventBus).pushUnread(2, 20);
    }

    @Test
    void sendGroupMessageSkipsDuplicateClientMsgId() {
        FriendChatMessage existing = message(88, 100);
        when(repository.findFirstBySenderIdAndClientMsgId(1, "g-1")).thenReturn(Optional.of(existing));

        MessageDTO result = service.sendGroupMessage(1, 10, "hi", "text", "g-1", null,
                null, false, userId -> 0);

        assertEquals(88, result.getId());
        verifyNoInteractions(groupService);
        verify(repository, never()).save(any(FriendChatMessage.class));
    }

    @Test
    void sendGroupMessageValidatesQuotedGroupMembership() {
        when(groupService.memberIds(10)).thenReturn(new LinkedHashSet<>(List.of(1)));
        when(conversationSupport.getOrCreateGroup(1, 10)).thenReturn(conversation(100, 1));
        FriendChatMessage quoted = message(9, 100);
        quoted.setGroupId(10);
        when(repository.findById(9)).thenReturn(Optional.of(quoted));

        service.sendGroupMessage(1, 10, "reply", "text", null, 9, null, false, userId -> 0);

        verify(groupService).assertMember(1, 10);
        ArgumentCaptor<FriendChatMessage> row = ArgumentCaptor.forClass(FriendChatMessage.class);
        verify(repository).save(row.capture());
        assertEquals(9, row.getValue().getQuoteMessageId());
    }

    @Test
    void sendGroupMessageStoresAttachmentId() {
        when(groupService.memberIds(10)).thenReturn(new LinkedHashSet<>(List.of(1)));
        when(conversationSupport.getOrCreateGroup(1, 10)).thenReturn(conversation(100, 1));
        ChatAttachment attachment = new ChatAttachment();
        attachment.setId(77);
        when(chatAttachmentService.requireForSend(1, "voice-1", 7)).thenReturn(attachment);

        service.sendGroupMessage(1, 10, "voice-1", "voice", null, null, null, false, userId -> 0);

        ArgumentCaptor<FriendChatMessage> row = ArgumentCaptor.forClass(FriendChatMessage.class);
        verify(repository).save(row.capture());
        assertEquals("77", row.getValue().getMessageContent());
        assertEquals(7, row.getValue().getMessageType());
    }

    @Test
    void sendSystemNoticeWritesSelfConversation() {
        when(conversationSupport.getOrCreate(7, 7)).thenReturn(conversation(70, 7));

        MessageDTO result = service.sendSystemNotice(7, "系统提示", () -> 3);

        assertEquals(7, result.getReceiverId());
        verify(repository).save(any(FriendChatMessage.class));
        verify(imEventBus).pushMessage(eq(7), any(MessageDTO.class));
        verify(imEventBus).pushUnread(7, 3);
    }

    @Test
    void sendSystemNoticeRejectsBlankContent() {
        assertThrows(IllegalArgumentException.class,
                () -> service.sendSystemNotice(7, "  ", () -> 0));
        verifyNoInteractions(transactionTemplate);
    }

    private void stubConversation(int userId, int targetUserId, int conversationId) {
        when(conversationSupport.getOrCreate(userId, targetUserId))
                .thenReturn(conversation(conversationId, userId));
    }

    private static UserConversation conversation(int id, int userId) {
        UserConversation conversation = new UserConversation();
        conversation.setId(id);
        conversation.setUserId(userId);
        conversation.setUnreadCount(0);
        return conversation;
    }

    private static FriendChatMessage message(int id, int conversationId) {
        FriendChatMessage message = new FriendChatMessage();
        message.setId(id);
        message.setConversationId(conversationId);
        message.setSenderId(1);
        message.setReceiverId(2);
        message.setMessageType(1);
        message.setMessageContent("existing");
        return message;
    }
}
