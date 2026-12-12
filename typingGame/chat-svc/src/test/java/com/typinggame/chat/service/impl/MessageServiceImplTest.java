package com.typinggame.chat.service.impl;

import com.typinggame.chat.service.application.ConversationQueryService;
import com.typinggame.chat.service.application.ConversationSupport;
import com.typinggame.chat.service.application.MessageDtoMapper;
import com.typinggame.chat.service.application.MessageReadService;
import com.typinggame.chat.service.application.NotificationQueryService;
import com.typinggame.chat.service.application.RecallMessageService;
import com.typinggame.chat.service.application.SendMessageService;
import com.typinggame.chat.service.friends.CanMessageGuard;
import com.typinggame.chat.support.client.UserSvcCanMessageAdapter;
import com.typinggame.chat.service.im.ImEventBus;
import com.typinggame.chat.service.im.MessagePolicy;
import com.typinggame.chat.repository.ChatAttachmentRepository;
import com.typinggame.chat.repository.ChatGroupRepository;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.SystemNotificationRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.service.ChatAttachmentService;
import com.typinggame.chat.service.application.GroupService;
import com.typinggame.chat.support.client.UserProfileClient;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.message.MessageDTO;
import com.typinggame.chat.entity.ChatAttachment;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.SystemNotification;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.enums.ReadStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.IntSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessageServiceImplTest {

    @Mock private FriendChatMessageRepository friendChatMessageRepository;
    @Mock private UserConversationRepository userConversationRepository;
    @Mock private UserProfileClient userProfileClient;
    @Mock private UserSvcCanMessageAdapter userSvcCanMessageAdapter;
    @Mock private ImEventBus imEventBus;
    @Mock private SystemNotificationRepository systemNotificationRepository;
    @Mock private ChatAttachmentService chatAttachmentService;
    @Mock private ChatAttachmentRepository chatAttachmentRepository;
    @Mock private GroupService groupService;
    @Mock private ChatGroupRepository chatGroupRepository;

    private MessageServiceImpl service;

    @BeforeEach
    void setUp() {
        MessageDtoMapper mapper = new MessageDtoMapper(userProfileClient, chatAttachmentRepository);
        ConversationSupport conversationSupport = new ConversationSupport(userConversationRepository);
        NotificationQueryService notificationQueryService = new NotificationQueryService(
                friendChatMessageRepository, systemNotificationRepository, userConversationRepository, mapper);
        CanMessageGuard canMessageGuard = new CanMessageGuard(userSvcCanMessageAdapter, "user-svc");
        // 真实 TransactionTemplate + mock 事务管理器：单测内事务模板直接执行回调
        TransactionTemplate transactionTemplate =
                new TransactionTemplate(mock(PlatformTransactionManager.class));
        SendMessageService sendMessageService = new SendMessageService(
                friendChatMessageRepository, canMessageGuard, chatAttachmentService,
                conversationSupport, mapper, imEventBus, groupService, transactionTemplate);
        RecallMessageService recallMessageService = new RecallMessageService(
                friendChatMessageRepository, userConversationRepository, groupService, mapper, imEventBus);
        ConversationQueryService conversationQueryService = new ConversationQueryService(
                userConversationRepository, friendChatMessageRepository, userProfileClient,
                chatGroupRepository, mapper);
        MessageReadService messageReadService = new MessageReadService(
                friendChatMessageRepository, userConversationRepository, imEventBus);
        service = new MessageServiceImpl(
                sendMessageService, recallMessageService, conversationQueryService,
                messageReadService, notificationQueryService);
    }

    private static UserConversation conversation(Integer unread) {
        UserConversation c = new UserConversation();
        c.setUnreadCount(unread);
        return c;
    }

    @Test
    void unreadCountSumsConversationsAndNotifications() {
        when(userConversationRepository.findByUserId(7))
                .thenReturn(List.of(conversation(2), conversation(null), conversation(3)));
        when(systemNotificationRepository.countByUserIdAndIsRead(7, false)).thenReturn(4L);

        assertEquals(9, service.getUnreadCount(7));
        verify(friendChatMessageRepository, never()).findAll();
    }

    @Test
    void marksOwnNotificationAsRead() {
        SystemNotification n = new SystemNotification();
        n.setIsRead(false);
        when(systemNotificationRepository.findByIdAndUserId(11, 7)).thenReturn(Optional.of(n));

        assertTrue(service.markNotificationAsRead(7, 11));
        assertTrue(n.getIsRead());
        verify(systemNotificationRepository).save(n);
    }

    @Test
    void cannotMarkSomeoneElsesNotification() {
        when(systemNotificationRepository.findByIdAndUserId(11, 8)).thenReturn(Optional.empty());

        assertFalse(service.markNotificationAsRead(8, 11));
        verify(systemNotificationRepository, never()).save(any());
    }

    @Test
    void textEmojiAndImageReuseClientMsgId() {
        when(friendChatMessageRepository.findFirstBySenderIdAndClientMsgId(3, "text-1"))
                .thenReturn(Optional.of(stored(21, MessagePolicy.TYPE_TEXT, "hi")));
        when(friendChatMessageRepository.findFirstBySenderIdAndClientMsgId(3, "emoji-1"))
                .thenReturn(Optional.of(stored(22, MessagePolicy.TYPE_EMOJI, "smile")));
        when(friendChatMessageRepository.findFirstBySenderIdAndClientMsgId(3, "image-1"))
                .thenReturn(Optional.of(stored(23, MessagePolicy.TYPE_IMAGE, "4")));
        ChatAttachment attachment = new ChatAttachment();
        attachment.setOriginalName("a.png");
        attachment.setMediaType("image/png");
        attachment.setSizeBytes(12L);
        when(chatAttachmentRepository.findById(4)).thenReturn(Optional.of(attachment));
        when(userProfileClient.fetchProfiles(any())).thenReturn(Map.of());

        assertEquals(21, service.sendMessage(3, 5, "hi", "text", "text-1").getId());
        assertEquals("emoji", service.sendMessage(3, 5, "smile", "emoji", "emoji-1").getType());
        MessageDTO image = service.sendMessage(3, 5, "4", "image", "image-1");
        assertEquals(23, image.getId());
        assertEquals("a.png", image.getAttachmentName());
        verify(friendChatMessageRepository, never()).save(any());
        verify(chatAttachmentService, never()).requireForSend(any(), any(), anyInt());
    }

    @Test
    void nonFriendAndBlockedCannotSend() {
        when(friendChatMessageRepository.findFirstBySenderIdAndClientMsgId(3, "c")).thenReturn(Optional.empty());
        when(userSvcCanMessageAdapter.canMessage(3, 5)).thenReturn(false);

        assertThrows(IllegalArgumentException.class, () -> service.sendMessage(3, 5, "hi", "text", "c"));
    }

    @Test
    void storesResolvedTypeOnBothRows() {
        stubAcceptedPair();
        ChatAttachment attachment = new ChatAttachment();
        attachment.setId(4);
        when(chatAttachmentService.requireForSend(3, "4", MessagePolicy.TYPE_IMAGE)).thenReturn(attachment);

        service.sendMessage(3, 5, "smile", "emoji", "e1");
        service.sendMessage(3, 5, "4", "image", "i1");

        ArgumentCaptor<FriendChatMessage> saved = ArgumentCaptor.forClass(FriendChatMessage.class);
        verify(friendChatMessageRepository, times(4)).save(saved.capture());
        assertEquals(MessagePolicy.TYPE_EMOJI, saved.getAllValues().get(0).getMessageType());
        assertEquals("smile", saved.getAllValues().get(0).getMessageContent());
        assertEquals(MessagePolicy.TYPE_EMOJI, saved.getAllValues().get(1).getMessageType());
        assertEquals(MessagePolicy.TYPE_IMAGE, saved.getAllValues().get(2).getMessageType());
        assertEquals("4", saved.getAllValues().get(2).getMessageContent());
    }

    @Test
    void recallMarksBothRowsAndRejectsTimeout() {
        FriendChatMessage senderRow = stored(11, MessagePolicy.TYPE_TEXT, "hi");
        senderRow.setClientMsgId("c1");
        senderRow.setSendTime(LocalDateTime.now());
        FriendChatMessage receiverRow = stored(12, MessagePolicy.TYPE_TEXT, "hi");
        receiverRow.setClientMsgId("c1");
        when(friendChatMessageRepository.findById(11)).thenReturn(Optional.of(senderRow));
        when(friendChatMessageRepository.findBySenderIdAndClientMsgId(3, "c1")).thenReturn(List.of(senderRow, receiverRow));

        service.recall(3, 11);

        assertTrue(senderRow.getIsRecall());
        assertTrue(receiverRow.getIsRecall());
        verify(imEventBus).pushRecall(eq(List.of(3, 5)), eq("c1"));

        senderRow.setIsRecall(false);
        senderRow.setSendTime(LocalDateTime.now().minusMinutes(3));
        BusinessException timeout = assertThrows(BusinessException.class, () -> service.recall(3, 11));
        assertEquals(400, timeout.getCode());
    }

    @Test
    void markAsReadUpdatesRowsOnBothConversations() {
        UserConversation mine = conversation(2);
        mine.setId(10);
        mine.setUserId(5);
        UserConversation theirs = conversation(0);
        theirs.setId(11);
        FriendChatMessage onMine = stored(1, MessagePolicy.TYPE_TEXT, "a");
        onMine.setConversationId(10);
        onMine.setReadStatus(ReadStatus.UNREAD.getCode());
        FriendChatMessage onTheirs = stored(2, MessagePolicy.TYPE_TEXT, "a");
        onTheirs.setConversationId(11);
        onTheirs.setReadStatus(ReadStatus.UNREAD.getCode());
        FriendChatMessage elsewhere = stored(3, MessagePolicy.TYPE_TEXT, "b");
        elsewhere.setConversationId(99);
        elsewhere.setReadStatus(ReadStatus.UNREAD.getCode());
        when(userConversationRepository.findByUserIdAndTargetUserId(5, 3)).thenReturn(Optional.of(mine));
        when(userConversationRepository.findByUserIdAndTargetUserId(3, 5)).thenReturn(Optional.of(theirs));
        when(friendChatMessageRepository.findByReceiverIdAndReadStatus(5, ReadStatus.UNREAD.getCode()))
                .thenReturn(List.of(onMine, onTheirs, elsewhere));
        when(friendChatMessageRepository.countByConversationIdAndSenderIdNotAndReadStatus(10, 5, ReadStatus.UNREAD.getCode()))
                .thenReturn(0);

        service.markAsReadByFriend(5, 3);

        assertEquals(ReadStatus.READ.getCode(), onMine.getReadStatus());
        assertEquals(ReadStatus.READ.getCode(), onTheirs.getReadStatus());
        assertEquals(ReadStatus.UNREAD.getCode(), elsewhere.getReadStatus());
        verify(imEventBus).pushRead(3, 5);
    }

    @Test
    void quoteSnapshotStoredOnBothRows() {
        stubAcceptedPair();
        FriendChatMessage quoted = stored(30, MessagePolicy.TYPE_TEXT, "被引用的消息");
        quoted.setConversationId(10);
        when(friendChatMessageRepository.findById(30)).thenReturn(Optional.of(quoted));

        service.sendMessage(3, 5, "回复", "text", "q1", 30);

        ArgumentCaptor<FriendChatMessage> saved = ArgumentCaptor.forClass(FriendChatMessage.class);
        verify(friendChatMessageRepository, times(2)).save(saved.capture());
        assertEquals(30, saved.getAllValues().get(0).getQuoteMessageId());
        assertEquals("被引用的消息", saved.getAllValues().get(0).getQuotePreview());
        assertEquals(30, saved.getAllValues().get(1).getQuoteMessageId());
    }

    @Test
    void strangerCannotQuote() {
        // 引用消息 8↔9 的会话，发送者 3 不在其中，发送被拒绝
        when(friendChatMessageRepository.findFirstBySenderIdAndClientMsgId(3, "q1")).thenReturn(Optional.empty());
        when(userSvcCanMessageAdapter.canMessage(3, 5)).thenReturn(true);
        FriendChatMessage quoted = stored(30, MessagePolicy.TYPE_TEXT, "别人的消息");
        quoted.setSenderId(8);
        quoted.setReceiverId(9);
        when(friendChatMessageRepository.findById(30)).thenReturn(Optional.of(quoted));

        assertThrows(IllegalArgumentException.class, () -> service.sendMessage(3, 5, "回复", "text", "q1", 30));
    }

    @Test
    void facadeDelegatesToApplicationServices() {
        SendMessageService send = mock(SendMessageService.class);
        RecallMessageService recall = mock(RecallMessageService.class);
        ConversationQueryService conversations = mock(ConversationQueryService.class);
        MessageReadService read = mock(MessageReadService.class);
        NotificationQueryService notifications = mock(NotificationQueryService.class);
        MessageServiceImpl facade = new MessageServiceImpl(send, recall, conversations, read, notifications);

        MessageDTO dto = new MessageDTO();
        dto.setId(1);
        when(conversations.getConversations(1)).thenReturn(List.of(dto));
        when(conversations.getConversationMessages(1, 2, 0, 20)).thenReturn(List.of(dto));
        when(conversations.getMessages(1, 2, 3)).thenReturn(List.of(dto));
        when(conversations.getMessagesBefore(1, 2, 9, 10)).thenReturn(List.of(dto));
        when(conversations.getConversationMessagesBefore(1, 7, 9, 10)).thenReturn(List.of(dto));
        when(send.send(any(), any(), any(), any(), any(), any(), any())).thenReturn(dto);
        when(send.sendGroupMessage(any(), any(), any(), any(), any(), any(), any(), anyBoolean(), any()))
                .thenReturn(dto);
        when(send.sendSystemNotice(any(), any(), any())).thenReturn(dto);
        when(recall.recall(1, 5)).thenReturn(dto);
        when(read.markMessageAsRead(1, 5)).thenReturn(true);
        when(read.deleteMessage(1, 5)).thenReturn(false);
        when(read.markAllSelfAddressedMessagesAsRead(eq(1), any())).thenReturn(3);
        when(notifications.getUnreadCount(2)).thenReturn(4);
        when(notifications.getUnreadCount(1)).thenReturn(6);
        when(notifications.getSystemMessages(1)).thenReturn(List.of(dto));
        when(notifications.markNotificationAsRead(1, 8)).thenReturn(true);
        when(notifications.markAllNotificationsAsRead(1)).thenReturn(2);

        assertSame(dto, facade.getConversations(1).get(0));
        assertSame(dto, facade.getConversationMessages(1, 2, 0, 20).get(0));
        assertSame(dto, facade.getMessages(1, 2, 3).get(0));
        assertSame(dto, facade.getMessagesBefore(1, 2, 9, 10).get(0));
        assertSame(dto, facade.getConversationMessagesBefore(1, 7, 9, 10).get(0));

        assertSame(dto, facade.sendMessage(1, 2, "hi", "text"));
        assertSame(dto, facade.sendMessage(1, 2, "hi", "text", "c"));
        assertSame(dto, facade.sendMessage(1, 2, "hi", "text", "c", 9));
        ArgumentCaptor<IntSupplier> unreadSuppliers = ArgumentCaptor.forClass(IntSupplier.class);
        verify(send, times(3)).send(eq(1), eq(2), eq("hi"), eq("text"), any(), any(), unreadSuppliers.capture());
        assertEquals(4, unreadSuppliers.getAllValues().get(0).getAsInt());

        assertSame(dto, facade.sendGroupMessage(1, 10, "hi", "text", "c", 9, List.of(2), true));
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Function<Integer, Integer>> unreadOf = ArgumentCaptor.forClass(Function.class);
        verify(send).sendGroupMessage(eq(1), eq(10), eq("hi"), eq("text"), eq("c"), eq(9),
                eq(List.of(2)), eq(true), unreadOf.capture());
        assertEquals(4, unreadOf.getValue().apply(2));

        assertSame(dto, facade.sendSystemNotice(1, "sys"));
        verify(send).sendSystemNotice(eq(1), eq("sys"), unreadSuppliers.capture());
        assertEquals(6, unreadSuppliers.getValue().getAsInt());

        assertTrue(facade.markMessageAsRead(1, 5));
        facade.markAllAsRead(1);
        verify(read).markAllAsRead(1);
        facade.markAsReadByFriend(1, 2);
        verify(read).markAsReadByFriend(eq(1), eq(2), any());
        facade.markConversationRead(1, 7);
        verify(read).markConversationRead(eq(1), eq(7), any());
        assertFalse(facade.deleteMessage(1, 5));
        assertSame(dto, facade.recall(1, 5));

        assertEquals(6, facade.getUnreadCount(1));
        assertSame(dto, facade.getSystemMessages(1).get(0));
        assertTrue(facade.markNotificationAsRead(1, 8));
        assertEquals(5, facade.markAllSystemMessagesAsRead(1));
        verify(read).markAllSelfAddressedMessagesAsRead(eq(1), any());
    }

    private void stubAcceptedPair() {
        UserConversation sender = conversation(0);
        sender.setId(10);
        sender.setUserId(3);
        sender.setTargetUserId(5);
        UserConversation receiver = conversation(0);
        receiver.setId(11);
        receiver.setUserId(5);
        receiver.setTargetUserId(3);
        when(friendChatMessageRepository.findFirstBySenderIdAndClientMsgId(eq(3), any())).thenReturn(Optional.empty());
        when(userSvcCanMessageAdapter.canMessage(3, 5)).thenReturn(true);
        when(userConversationRepository.findByUserIdAndTargetUserId(3, 5)).thenReturn(Optional.of(sender));
        when(userConversationRepository.findByUserIdAndTargetUserId(5, 3)).thenReturn(Optional.of(receiver));
        when(friendChatMessageRepository.maxServerSeq(any())).thenReturn(0);
        when(friendChatMessageRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(userProfileClient.fetchProfiles(any())).thenReturn(Map.of());
        when(userConversationRepository.findByUserId(5)).thenReturn(List.of(receiver));
        when(systemNotificationRepository.countByUserIdAndIsRead(5, false)).thenReturn(0L);
    }

    private static FriendChatMessage stored(int id, int type, String content) {
        FriendChatMessage message = new FriendChatMessage();
        message.setId(id);
        message.setSenderId(3);
        message.setReceiverId(5);
        message.setMessageType(type);
        message.setMessageContent(content);
        message.setReadStatus(ReadStatus.UNREAD.getCode());
        message.setSendTime(LocalDateTime.now());
        return message;
    }
}
