package com.typinggame.chat.service.application;

import com.typinggame.chat.entity.ChatAttachment;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.SystemNotification;
import com.typinggame.chat.repository.ChatAttachmentRepository;
import com.typinggame.chat.service.im.MessagePolicy;
import com.typinggame.chat.support.client.UserProfileClient;
import com.typinggame.dto.message.MessageDTO;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.enums.ReadStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 消息 DTO 装配：资料昵称回退、撤回置空内容、群行归属表达、附件元数据补齐、
 * 系统通知文案与列表预览/内容归一。
 */
class MessageDtoMapperTest {

    private UserProfileClient userProfileClient;
    private ChatAttachmentRepository chatAttachmentRepository;
    private MessageDtoMapper mapper;

    @BeforeEach
    void setUp() {
        userProfileClient = mock(UserProfileClient.class);
        chatAttachmentRepository = mock(ChatAttachmentRepository.class);
        mapper = new MessageDtoMapper(userProfileClient, chatAttachmentRepository);
    }

    @Test
    void toDtoEnrichesProfilesAndAttachmentMetadata() {
        FriendChatMessage message = message(1, 5);
        message.setSenderId(1);
        message.setReceiverId(0);
        message.setGroupId(10);
        message.setMessageContent("5");
        message.setReadStatus(ReadStatus.READ.getCode());
        message.setSendTime(LocalDateTime.now());
        when(userProfileClient.fetchProfiles(any())).thenReturn(Map.of(1, profile(1, "alice", "Alice")));
        ChatAttachment attachment = new ChatAttachment();
        attachment.setOriginalName("a.png");
        attachment.setMediaType("image/png");
        attachment.setSizeBytes(12L);
        when(chatAttachmentRepository.findById(5)).thenReturn(Optional.of(attachment));

        MessageDTO dto = mapper.toDto(message);

        assertEquals("Alice", dto.getSenderName());
        assertEquals(2, dto.getConversationType());
        assertEquals(10, dto.getGroupId());
        assertTrue(dto.getIsRead());
        assertEquals("a.png", dto.getAttachmentName());
        assertEquals("image/png", dto.getAttachmentMediaType());
        assertEquals(12L, dto.getAttachmentSize());
        assertNull(dto.getReceiverName());
    }

    @Test
    void toDtoFallsBackToUsernameAndHidesRecalledContent() {
        FriendChatMessage message = message(2, MessagePolicy.TYPE_IMAGE);
        message.setSenderId(1);
        message.setReceiverId(2);
        message.setIsRecall(true);
        when(userProfileClient.fetchProfiles(any())).thenReturn(Map.of(
                1, profile(1, "alice", " "),
                2, profile(2, "bob", "Bob")));

        MessageDTO dto = mapper.toDto(message);

        assertEquals("alice", dto.getSenderName());
        assertEquals("Bob", dto.getReceiverName());
        assertTrue(dto.getRecalled());
        assertEquals("", dto.getContent());
        assertNull(dto.getAttachmentName());
        verify(chatAttachmentRepository, never()).findById(any());
    }

    @Test
    void toDtoDefaultsNullTypeAndTreatsSelfEmojiAsSystem() {
        FriendChatMessage message = message(3, null);
        message.setSenderId(7);
        message.setReceiverId(7);
        when(userProfileClient.fetchProfiles(any())).thenReturn(Map.of());

        MessageDTO dto = mapper.toDto(message);
        assertEquals("text", dto.getType());
        assertEquals("hello", dto.getContent());
        assertEquals(1, dto.getConversationType());

        message.setMessageType(MessagePolicy.TYPE_EMOJI);
        when(userProfileClient.fetchProfiles(any())).thenReturn(Map.of());
        assertEquals("system", mapper.toDto(message).getType());
    }

    @Test
    void toDtoIgnoresNonNumericAttachmentContent() {
        FriendChatMessage message = message(4, MessagePolicy.TYPE_IMAGE);
        message.setSenderId(1);
        message.setReceiverId(0);
        message.setMessageContent("not-a-number");
        when(userProfileClient.fetchProfiles(any())).thenReturn(Map.of());

        MessageDTO dto = mapper.toDto(message);

        assertNull(dto.getAttachmentName());
        verify(chatAttachmentRepository, never()).findById(any());
    }

    @Test
    void notificationToDtoComposesTitleAndContent() {
        SystemNotification notification = new SystemNotification();
        notification.setId(8);
        notification.setUserId(2);
        notification.setNotificationTitle("维护");
        notification.setNotificationContent("今晚停服");
        notification.setSendTime(LocalDateTime.now());
        notification.setIsRead(true);

        MessageDTO dto = mapper.notificationToDto(notification);

        assertEquals(8, dto.getId());
        assertEquals(0, dto.getSenderId());
        assertEquals("系统", dto.getSenderName());
        assertEquals("维护：今晚停服", dto.getContent());
        assertTrue(dto.getIsRead());
        assertEquals(MessageDtoMapper.NOTIFICATION_TYPE, dto.getType());
    }

    @Test
    void previewMapsRecallAndAttachmentPlaceholders() {
        FriendChatMessage recalled = message(9, MessagePolicy.TYPE_TEXT);
        recalled.setIsRecall(true);
        assertEquals("已撤回", MessageDtoMapper.preview(recalled));

        assertEquals("[表情]", MessageDtoMapper.preview(message(9, MessagePolicy.TYPE_EMOJI)));
        assertEquals("[图片]", MessageDtoMapper.preview(message(9, MessagePolicy.TYPE_IMAGE)));
        assertEquals("[文件]", MessageDtoMapper.preview(message(9, MessagePolicy.TYPE_FILE)));
        assertEquals("[语音]", MessageDtoMapper.preview(message(9, MessagePolicy.TYPE_VOICE)));
        assertEquals("[表情包]", MessageDtoMapper.preview(message(9, MessagePolicy.TYPE_STICKER)));
        assertEquals("hello", MessageDtoMapper.preview(message(9, null)));
    }

    @Test
    void normalizeContentKeepsTextRawAndTrimsEmoji() {
        assertEquals(" a ", MessageDtoMapper.normalizeContent(MessagePolicy.TYPE_TEXT, " a "));
        assertEquals("smile", MessageDtoMapper.normalizeContent(MessagePolicy.TYPE_EMOJI, " smile "));
        assertThrows(IllegalArgumentException.class,
                () -> MessageDtoMapper.normalizeContent(MessagePolicy.TYPE_EMOJI, "unknown"));
        assertThrows(IllegalArgumentException.class,
                () -> MessageDtoMapper.normalizeContent(MessagePolicy.TYPE_TEXT, " "));
    }

    @Test
    void attachmentOfReturnsEmptyForNullContent() {
        FriendChatMessage message = message(10, MessagePolicy.TYPE_FILE);
        message.setSenderId(1);
        message.setReceiverId(0);
        message.setMessageContent(null);
        when(userProfileClient.fetchProfiles(any())).thenReturn(Map.of());

        MessageDTO dto = mapper.toDto(message);

        assertFalse(dto.getRecalled());
        assertNull(dto.getAttachmentName());
    }

    private static FriendChatMessage message(int id, Integer messageType) {
        FriendChatMessage message = new FriendChatMessage();
        message.setId(id);
        message.setConversationId(100);
        message.setMessageType(messageType);
        message.setMessageContent("hello");
        message.setReadStatus(ReadStatus.UNREAD.getCode());
        return message;
    }

    private static UserProfileDTO profile(int userId, String username, String nickname) {
        UserProfileDTO profile = new UserProfileDTO();
        profile.setUserId(userId);
        profile.setUsername(username);
        profile.setNickname(nickname);
        return profile;
    }
}
