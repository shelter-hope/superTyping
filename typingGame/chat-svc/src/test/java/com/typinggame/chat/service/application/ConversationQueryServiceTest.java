package com.typinggame.chat.service.application;

import com.typinggame.chat.entity.ChatGroup;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.chat.repository.ChatGroupRepository;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.support.client.UserProfileClient;
import com.typinggame.dto.message.MessageDTO;
import com.typinggame.dto.user.UserProfileDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 会话查询契约：会话行归属即 ACL；群名批量装载；缺失资料/群过滤；历史分页参数夹取。
 */
class ConversationQueryServiceTest {

    private UserConversationRepository userConversationRepository;
    private FriendChatMessageRepository friendChatMessageRepository;
    private UserProfileClient userProfileClient;
    private ChatGroupRepository chatGroupRepository;
    private MessageDtoMapper messageDtoMapper;
    private ConversationQueryService service;

    @BeforeEach
    void setUp() {
        userConversationRepository = mock(UserConversationRepository.class);
        friendChatMessageRepository = mock(FriendChatMessageRepository.class);
        userProfileClient = mock(UserProfileClient.class);
        chatGroupRepository = mock(ChatGroupRepository.class);
        messageDtoMapper = mock(MessageDtoMapper.class);
        service = new ConversationQueryService(userConversationRepository, friendChatMessageRepository,
                userProfileClient, chatGroupRepository, messageDtoMapper);
    }

    @Test
    void conversationListMergesGroupsAndSinglesAndSkipsMissingReferences() {
        UserConversation group = conversation(1, 3, null);
        group.setGroupId(10);
        group.setHasMention(true);
        group.setIsMute(true);
        group.setLastMessageId(99);
        group.setLastMessageContent("hi");
        group.setUnreadCount(2);
        UserConversation missingGroup = conversation(2, 3, null);
        missingGroup.setGroupId(11);
        UserConversation single = conversation(3, 3, 5);
        single.setUnreadCount(0);
        UserConversation missingUser = conversation(4, 3, 6);
        when(userConversationRepository.findByUserId(3))
                .thenReturn(List.of(group, missingGroup, single, missingUser));
        ChatGroup chatGroup = new ChatGroup();
        chatGroup.setId(10);
        chatGroup.setName("战队");
        when(chatGroupRepository.findAllById(any())).thenReturn(List.of(chatGroup));
        UserProfileDTO profile = new UserProfileDTO();
        profile.setUserId(5);
        profile.setUsername("bob");
        profile.setNickname("小博");
        profile.setAvatar("a.png");
        when(userProfileClient.fetchProfile(5)).thenReturn(profile);
        when(userProfileClient.fetchProfile(6)).thenReturn(null);

        List<MessageDTO> result = service.getConversations(3);

        assertEquals(2, result.size());
        MessageDTO groupDto = result.get(0);
        assertEquals(10, groupDto.getGroupId());
        assertEquals("战队", groupDto.getSenderName());
        assertEquals(Integer.valueOf(ConversationSupport.CONV_GROUP), groupDto.getConversationType());
        assertTrue(groupDto.getHasMention());
        assertTrue(groupDto.getIsMute());
        assertEquals(99, groupDto.getId());
        assertEquals(2, groupDto.getUnreadCount());
        assertFalse(groupDto.getIsRead());

        MessageDTO singleDto = result.get(1);
        assertEquals(5, singleDto.getSenderId());
        assertEquals("小博", singleDto.getSenderName());
        assertEquals("a.png", singleDto.getSenderAvatar());
        assertEquals(Integer.valueOf(ConversationSupport.CONV_SINGLE), singleDto.getConversationType());
        assertTrue(singleDto.getIsRead());
        assertNull(singleDto.getGroupId());
    }

    @Test
    void conversationListFallsBackToUsernameWhenNicknameBlank() {
        UserConversation single = conversation(3, 3, 5);
        when(userConversationRepository.findByUserId(3)).thenReturn(List.of(single));
        when(chatGroupRepository.findAllById(any())).thenReturn(List.of());
        UserProfileDTO profile = new UserProfileDTO();
        profile.setUserId(5);
        profile.setUsername("bob");
        profile.setNickname("  ");
        when(userProfileClient.fetchProfile(5)).thenReturn(profile);

        List<MessageDTO> result = service.getConversations(3);

        assertEquals("bob", result.get(0).getSenderName());
    }

    @Test
    void conversationMessagesRequireConversationOwnership() {
        when(userConversationRepository.findByIdAndUserId(7, 3)).thenReturn(Optional.empty());
        assertTrue(service.getConversationMessages(3, 7, 0, 20).isEmpty());

        when(userConversationRepository.findByIdAndUserId(7, 3))
                .thenReturn(Optional.of(conversation(7, 3, 5)));
        FriendChatMessage message = new FriendChatMessage();
        message.setId(1);
        when(friendChatMessageRepository.findByConversationIdOrderBySendTimeDesc(eq(7), any(Pageable.class)))
                .thenReturn(List.of(message));
        MessageDTO dto = new MessageDTO();
        dto.setId(1);
        when(messageDtoMapper.toDto(message)).thenReturn(dto);

        List<MessageDTO> messages = service.getConversationMessages(3, 7, 2, 15);

        assertEquals(1, messages.size());
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(friendChatMessageRepository)
                .findByConversationIdOrderBySendTimeDesc(eq(7), pageable.capture());
        assertEquals(2, pageable.getValue().getPageNumber());
        assertEquals(15, pageable.getValue().getPageSize());
    }

    @Test
    void messagesByFriendUsesConversationAndDefaultsOffset() {
        when(userConversationRepository.findByUserIdAndTargetUserId(3, 5)).thenReturn(Optional.empty());
        assertTrue(service.getMessages(3, 5, 1).isEmpty());

        when(userConversationRepository.findByUserIdAndTargetUserId(3, 5))
                .thenReturn(Optional.of(conversation(8, 3, 5)));
        when(friendChatMessageRepository.findByConversationIdOrderBySendTimeDesc(eq(8), any(Pageable.class)))
                .thenReturn(List.of());

        service.getMessages(3, 5, null);
        service.getMessages(3, 5, -3);
        service.getMessages(3, 5, 2);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(friendChatMessageRepository, org.mockito.Mockito.times(3))
                .findByConversationIdOrderBySendTimeDesc(eq(8), pageable.capture());
        assertEquals(List.of(0, 0, 2),
                pageable.getAllValues().stream().map(Pageable::getPageNumber).toList());
    }

    @Test
    void messagesBeforeClampsLimitAndChoosesCursorQuery() {
        when(userConversationRepository.findByUserIdAndTargetUserId(3, 5)).thenReturn(Optional.empty());
        assertTrue(service.getMessagesBefore(3, 5, null, 10).isEmpty());

        when(userConversationRepository.findByUserIdAndTargetUserId(3, 5))
                .thenReturn(Optional.of(conversation(8, 3, 5)));
        when(friendChatMessageRepository.findByConversationIdOrderBySendTimeDesc(eq(8), any(Pageable.class)))
                .thenReturn(List.of());
        when(friendChatMessageRepository.findByConversationIdAndIdLessThanOrderByIdDesc(
                eq(8), anyInt(), any(Pageable.class))).thenReturn(List.of());

        service.getMessagesBefore(3, 5, null, 0);
        service.getMessagesBefore(3, 5, 50, 100);

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(friendChatMessageRepository)
                .findByConversationIdOrderBySendTimeDesc(eq(8), pageable.capture());
        assertEquals(1, pageable.getValue().getPageSize());

        ArgumentCaptor<Pageable> cursorPage = ArgumentCaptor.forClass(Pageable.class);
        verify(friendChatMessageRepository)
                .findByConversationIdAndIdLessThanOrderByIdDesc(eq(8), eq(50), cursorPage.capture());
        assertEquals(50, cursorPage.getValue().getPageSize());
    }

    @Test
    void groupMessagesBeforeRequiresConversationOwnership() {
        when(userConversationRepository.findByIdAndUserId(7, 3)).thenReturn(Optional.empty());
        assertTrue(service.getConversationMessagesBefore(3, 7, null, 10).isEmpty());

        when(userConversationRepository.findByIdAndUserId(7, 3))
                .thenReturn(Optional.of(conversation(7, 3, null)));
        when(friendChatMessageRepository.findByConversationIdOrderBySendTimeDesc(eq(7), any(Pageable.class)))
                .thenReturn(List.of());

        assertEquals(0, service.getConversationMessagesBefore(3, 7, null, 10).size());
    }

    private static UserConversation conversation(int id, int userId, Integer targetUserId) {
        UserConversation conversation = new UserConversation();
        conversation.setId(id);
        conversation.setUserId(userId);
        conversation.setTargetUserId(targetUserId == null ? -1 : targetUserId);
        return conversation;
    }
}
