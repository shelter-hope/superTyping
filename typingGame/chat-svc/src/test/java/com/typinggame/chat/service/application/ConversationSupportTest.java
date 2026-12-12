package com.typinggame.chat.service.application;

import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.chat.repository.UserConversationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 会话行创建幂等、群会话负数编码、预览/未读/@红点更新口径。
 */
class ConversationSupportTest {

    private UserConversationRepository repository;
    private ConversationSupport support;

    @BeforeEach
    void setUp() {
        repository = mock(UserConversationRepository.class);
        support = new ConversationSupport(repository);
    }

    @Test
    void getOrCreateReturnsExistingRow() {
        UserConversation existing = new UserConversation();
        when(repository.findByUserIdAndTargetUserId(1, 2)).thenReturn(Optional.of(existing));

        assertSame(existing, support.getOrCreate(1, 2));
        verify(repository, never()).save(any());
    }

    @Test
    void getOrCreateCreatesSingleConversation() {
        when(repository.findByUserIdAndTargetUserId(1, 2)).thenReturn(Optional.empty());

        UserConversation created = support.getOrCreate(1, 2);

        assertEquals(1, created.getUserId());
        assertEquals(2, created.getTargetUserId());
        assertEquals(ConversationSupport.CONV_SINGLE, created.getConvType());
        assertEquals(0, created.getUnreadCount());
        verify(repository).save(created);
    }

    @Test
    void getOrCreateGroupEncodesNegativeTarget() {
        when(repository.findByUserIdAndGroupId(1, 10)).thenReturn(Optional.empty());

        UserConversation created = support.getOrCreateGroup(1, 10);

        assertEquals(-10, created.getTargetUserId());
        assertEquals(10, created.getGroupId());
        assertEquals(ConversationSupport.CONV_GROUP, created.getConvType());
        assertEquals(0, created.getUnreadCount());
        assertFalse(created.getHasMention());
        verify(repository).save(created);
    }

    @Test
    void updateLastMessageCountsIncomingAndMention() {
        UserConversation conversation = conversation(2);
        FriendChatMessage message = message(1, "hello");
        message.setMentionUserIds("5,2");
        message.setSendTime(LocalDateTime.now());

        support.updateLastMessage(conversation, message);

        assertEquals(1, conversation.getLastMessageId());
        assertEquals("hello", conversation.getLastMessageContent());
        assertEquals(message.getSendTime(), conversation.getLastMessageTime());
        assertEquals(1, conversation.getUnreadCount());
        assertTrue(conversation.getHasMention());
        verify(repository).save(conversation);
    }

    @Test
    void updateLastMessageSkipsOwnMessageAndMention() {
        UserConversation conversation = conversation(2);
        FriendChatMessage message = message(1, "mine");
        message.setSenderId(2);
        message.setMentionUserIds("all");

        support.updateLastMessage(conversation, message);

        assertEquals(0, conversation.getUnreadCount());
        assertFalse(conversation.getHasMention());
    }

    @Test
    void updateLastMessageCountsSelfAddressedSystemNotice() {
        UserConversation conversation = conversation(2);
        FriendChatMessage message = message(1, "notice");
        message.setSenderId(2);
        message.setReceiverId(2);

        support.updateLastMessage(conversation, message);

        assertEquals(1, conversation.getUnreadCount());
    }

    @Test
    void updateLastMessageUsesPlaceholderForGroupAttachment() {
        UserConversation conversation = conversation(2);
        FriendChatMessage message = message(1, "5");
        message.setMessageType(com.typinggame.chat.service.im.MessagePolicy.TYPE_IMAGE);

        support.updateLastMessage(conversation, message);

        assertEquals("[图片]", conversation.getLastMessageContent());
    }

    @Test
    void mentionsSupportsAllAndSpecificUser() {
        assertFalse(ConversationSupport.mentions(2, null));
        assertFalse(ConversationSupport.mentions(2, "  "));
        assertTrue(ConversationSupport.mentions(2, "all"));
        assertTrue(ConversationSupport.mentions(2, "1, 2"));
        assertFalse(ConversationSupport.mentions(2, "1,3"));
    }

    private static UserConversation conversation(int userId) {
        UserConversation conversation = new UserConversation();
        conversation.setId(10);
        conversation.setUserId(userId);
        conversation.setUnreadCount(0);
        conversation.setHasMention(false);
        return conversation;
    }

    private static FriendChatMessage message(int id, String content) {
        FriendChatMessage message = new FriendChatMessage();
        message.setId(id);
        message.setSenderId(1);
        message.setReceiverId(0);
        message.setMessageContent(content);
        message.setMessageType(1);
        message.setSendTime(LocalDateTime.now());
        return message;
    }
}
