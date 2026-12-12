package com.typinggame.chat.service.application;

import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.chat.service.im.ImEventBus;
import com.typinggame.enums.ReadStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 已读语义：系统私信/自助表情是「自发自收」，必须能标记已读并同步会话未读计数。
 */
@ExtendWith(MockitoExtension.class)
class MessageReadServiceTest {

    @Mock private FriendChatMessageRepository friendChatMessageRepository;
    @Mock private UserConversationRepository userConversationRepository;
    @Mock private ImEventBus imEventBus;

    private MessageReadService service;

    @BeforeEach
    void setUp() {
        service = new MessageReadService(friendChatMessageRepository, userConversationRepository, imEventBus);
    }

    @Test
    void selfAddressedMessageCanBeMarkedRead() {
        UserConversation conv = conversation(10, 7, 1);
        FriendChatMessage message = message(1, 10, 7, 7);
        when(friendChatMessageRepository.findById(1)).thenReturn(Optional.of(message));
        when(userConversationRepository.findByIdAndUserId(10, 7)).thenReturn(Optional.of(conv));

        assertTrue(service.markMessageAsRead(7, 1));

        assertEquals(ReadStatus.READ.getCode(), message.getReadStatus());
        assertEquals(0, conv.getUnreadCount());
        verify(friendChatMessageRepository).save(message);
    }

    @Test
    void ownOutgoingMessageCannotBeMarkedRead() {
        UserConversation conv = conversation(10, 7, 0);
        FriendChatMessage message = message(2, 10, 7, 5);
        when(friendChatMessageRepository.findById(2)).thenReturn(Optional.of(message));
        when(userConversationRepository.findByIdAndUserId(10, 7)).thenReturn(Optional.of(conv));

        assertFalse(service.markMessageAsRead(7, 2));
        verify(friendChatMessageRepository, never()).save(any());
    }

    @Test
    void conversationReadIncludesSelfAddressedUnread() {
        UserConversation conv = conversation(10, 7, 2);
        FriendChatMessage self = message(3, 10, 7, 7);
        FriendChatMessage fromFriend = message(4, 10, 5, 7);
        when(userConversationRepository.findByIdAndUserId(10, 7)).thenReturn(Optional.of(conv));
        when(friendChatMessageRepository.findByConversationIdAndReadStatus(10, ReadStatus.UNREAD.getCode()))
                .thenReturn(List.of(self, fromFriend));

        service.markConversationRead(7, 10, null);

        assertEquals(ReadStatus.READ.getCode(), self.getReadStatus());
        assertEquals(ReadStatus.READ.getCode(), fromFriend.getReadStatus());
        assertEquals(0, conv.getUnreadCount());
    }

    @Test
    void markAllSelfAddressedClearsUnreadAndPushesTotal() {
        UserConversation conv = conversation(10, 7, 2);
        FriendChatMessage first = message(5, 10, 7, 7);
        FriendChatMessage second = message(6, 10, 7, 7);
        when(friendChatMessageRepository.findBySenderIdAndReceiverIdAndReadStatus(
                7, 7, ReadStatus.UNREAD.getCode())).thenReturn(List.of(first, second));
        when(userConversationRepository.findByUserIdAndTargetUserId(7, 7)).thenReturn(Optional.of(conv));

        int count = service.markAllSelfAddressedMessagesAsRead(7, () -> 3);

        assertEquals(2, count);
        assertEquals(ReadStatus.READ.getCode(), first.getReadStatus());
        assertEquals(ReadStatus.READ.getCode(), second.getReadStatus());
        assertEquals(0, conv.getUnreadCount());
        verify(imEventBus).pushUnread(7, 3);
    }

    @Test
    void markAllSelfAddressedWithNoUnreadDoesNothing() {
        when(friendChatMessageRepository.findBySenderIdAndReceiverIdAndReadStatus(
                7, 7, ReadStatus.UNREAD.getCode())).thenReturn(List.of());

        assertEquals(0, service.markAllSelfAddressedMessagesAsRead(7, () -> 0));
        verify(friendChatMessageRepository, never()).saveAll(any());
        verify(imEventBus, never()).pushUnread(any(), anyInt());
    }

    @Test
    void markMessageAsReadRejectsMissingAndAlreadyReadMessages() {
        when(friendChatMessageRepository.findById(99)).thenReturn(Optional.empty());
        assertFalse(service.markMessageAsRead(7, 99));

        FriendChatMessage read = message(2, 10, 5, 7);
        read.setReadStatus(ReadStatus.READ.getCode());
        when(friendChatMessageRepository.findById(2)).thenReturn(Optional.of(read));
        when(userConversationRepository.findByIdAndUserId(10, 7))
                .thenReturn(Optional.of(conversation(10, 7, 0)));

        assertFalse(service.markMessageAsRead(7, 2));
        verify(friendChatMessageRepository, never()).save(read);
    }

    @Test
    void markAllAsReadClearsEveryConversation() {
        UserConversation first = conversation(10, 7, 2);
        UserConversation second = conversation(11, 7, 1);
        when(userConversationRepository.findByUserId(7)).thenReturn(List.of(first, second));
        when(userConversationRepository.findByIdAndUserId(10, 7)).thenReturn(Optional.of(first));
        when(userConversationRepository.findByIdAndUserId(11, 7)).thenReturn(Optional.of(second));
        when(friendChatMessageRepository.findByConversationIdAndReadStatus(any(), any()))
                .thenReturn(List.of());

        service.markAllAsRead(7);

        assertEquals(0, first.getUnreadCount());
        assertEquals(0, second.getUnreadCount());
        verify(userConversationRepository).save(first);
        verify(userConversationRepository).save(second);
    }

    @Test
    void markConversationReadSkipsUnknownConversationAndPushesTotalWhenProvided() {
        when(userConversationRepository.findByIdAndUserId(10, 7)).thenReturn(Optional.empty());
        service.markConversationRead(7, 10, () -> 5);
        verify(imEventBus, never()).pushUnread(any(), anyInt());

        UserConversation conv = conversation(11, 7, 2);
        when(userConversationRepository.findByIdAndUserId(11, 7)).thenReturn(Optional.of(conv));
        when(friendChatMessageRepository.findByConversationIdAndReadStatus(11, ReadStatus.UNREAD.getCode()))
                .thenReturn(List.of());

        service.markConversationRead(7, 11, () -> 4);

        assertEquals(0, conv.getUnreadCount());
        verify(imEventBus).pushUnread(7, 4);
    }

    @Test
    void markAsReadByFriendSkipsUnknownConversation() {
        when(userConversationRepository.findByUserIdAndTargetUserId(7, 5)).thenReturn(Optional.empty());

        service.markAsReadByFriend(7, 5, () -> 0);

        verify(friendChatMessageRepository, never()).saveAll(any());
    }

    @Test
    void deleteMessageGuardsOwnership() {
        when(friendChatMessageRepository.findById(1)).thenReturn(Optional.empty());
        assertFalse(service.deleteMessage(7, 1));

        FriendChatMessage foreign = message(2, 10, 5, 9);
        when(friendChatMessageRepository.findById(2)).thenReturn(Optional.of(foreign));
        when(userConversationRepository.findByIdAndUserId(10, 7)).thenReturn(Optional.empty());
        assertFalse(service.deleteMessage(7, 2));
        verify(friendChatMessageRepository, never()).delete(foreign);

        FriendChatMessage owned = message(3, 10, 5, 7);
        when(friendChatMessageRepository.findById(3)).thenReturn(Optional.of(owned));
        when(userConversationRepository.findByIdAndUserId(10, 7))
                .thenReturn(Optional.of(conversation(10, 7, 0)));
        assertTrue(service.deleteMessage(7, 3));
        verify(friendChatMessageRepository).delete(owned);

        // 自己发出的消息即使没有会话行也允许删除
        FriendChatMessage sentByMe = message(4, 11, 7, 5);
        when(friendChatMessageRepository.findById(4)).thenReturn(Optional.of(sentByMe));
        when(userConversationRepository.findByIdAndUserId(11, 7)).thenReturn(Optional.empty());
        assertTrue(service.deleteMessage(7, 4));
        verify(friendChatMessageRepository).delete(sentByMe);
    }

    private static UserConversation conversation(int id, int userId, int unreadCount) {
        UserConversation conv = new UserConversation();
        conv.setId(id);
        conv.setUserId(userId);
        conv.setUnreadCount(unreadCount);
        return conv;
    }

    private static FriendChatMessage message(int id, int conversationId, int senderId, int receiverId) {
        FriendChatMessage message = new FriendChatMessage();
        message.setId(id);
        message.setConversationId(conversationId);
        message.setSenderId(senderId);
        message.setReceiverId(receiverId);
        message.setReadStatus(ReadStatus.UNREAD.getCode());
        return message;
    }
}
