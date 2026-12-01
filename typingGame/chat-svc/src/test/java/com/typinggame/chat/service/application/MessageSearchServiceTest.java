package com.typinggame.chat.service.application;

import com.typinggame.chat.repository.ChatAttachmentRepository;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.chat.support.client.UserProfileClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 消息搜索单测：关键词归一/会话范围限定、around 窗口拼装与 ACL。
 */
@ExtendWith(MockitoExtension.class)
class MessageSearchServiceTest {

    @Mock private FriendChatMessageRepository friendChatMessageRepository;
    @Mock private UserConversationRepository userConversationRepository;
    @Mock private UserProfileClient userProfileClient;

    private MessageSearchService service;

    @BeforeEach
    void setUp() {
        MessageDtoMapper mapper = new MessageDtoMapper(userProfileClient, mock(ChatAttachmentRepository.class));
        service = new MessageSearchService(friendChatMessageRepository, userConversationRepository, mapper);
    }

    @Test
    void blankKeywordReturnsEmptyWithoutQuery() {
        assertTrue(service.search(7, "  ", null).isEmpty());
        assertTrue(service.search(7, null, null).isEmpty());
        verify(userConversationRepository, never()).findByUserId(any());
    }

    @Test
    void searchScopesToOwnConversationsAndEscapesLike() {
        UserConversation mine = new UserConversation();
        mine.setId(10);
        when(userConversationRepository.findByUserId(7)).thenReturn(List.of(mine));
        FriendChatMessage hit = row(20, 10);
        when(friendChatMessageRepository.searchInConversations(eq(List.of(10)), eq("%a\\_b%"), any(Pageable.class)))
                .thenReturn(List.of(hit));
        when(userProfileClient.fetchProfiles(any())).thenReturn(Map.of());

        var results = service.search(7, "a_b", null);
        assertEquals(1, results.size());
        assertEquals(20, results.get(0).getId());
    }

    @Test
    void aroundAssemblesWindowInSendOrder() {
        UserConversation mine = new UserConversation();
        mine.setId(10);
        when(userConversationRepository.findByIdAndUserId(10, 7)).thenReturn(Optional.of(mine));
        FriendChatMessage anchor = row(50, 10);
        when(friendChatMessageRepository.findById(50)).thenReturn(Optional.of(anchor));
        // before 倒序返回 [45, 40]，拼装后应反转
        when(friendChatMessageRepository.findByConversationIdAndIdLessThanOrderByIdDesc(eq(10), eq(50), any(Pageable.class)))
                .thenReturn(new java.util.ArrayList<>(List.of(row(45, 10), row(40, 10))));
        when(friendChatMessageRepository.findByConversationIdAndIdGreaterThanOrderByIdAsc(eq(10), eq(50), any(Pageable.class)))
                .thenReturn(List.of(row(55, 10)));
        when(userProfileClient.fetchProfiles(any())).thenReturn(Map.of());

        List<com.typinggame.dto.message.MessageDTO> window = service.around(7, 10, 50, 5, 5);
        assertEquals(List.of(40, 45, 50, 55),
                window.stream().map(com.typinggame.dto.message.MessageDTO::getId).toList());
    }

    @Test
    void aroundRejectsForeignConversation() {
        when(userConversationRepository.findByIdAndUserId(10, 9)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.around(9, 10, 50, null, null));
        verify(friendChatMessageRepository, never()).findById(any());
    }

    @Test
    void aroundRejectsMessageOutsideConversation() {
        UserConversation mine = new UserConversation();
        mine.setId(10);
        when(userConversationRepository.findByIdAndUserId(10, 7)).thenReturn(Optional.of(mine));
        FriendChatMessage anchor = row(50, 99);
        when(friendChatMessageRepository.findById(50)).thenReturn(Optional.of(anchor));
        assertThrows(IllegalArgumentException.class, () -> service.around(7, 10, 50, null, null));
    }

    private static FriendChatMessage row(int id, int conversationId) {
        FriendChatMessage message = new FriendChatMessage();
        message.setId(id);
        message.setSenderId(3);
        message.setReceiverId(7);
        message.setConversationId(conversationId);
        message.setMessageType(1);
        message.setMessageContent("hi");
        return message;
    }
}
