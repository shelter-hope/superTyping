package com.typinggame.chat.service.application;

import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.service.im.ImEventBus;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.message.MessageDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 撤回契约：归属与时间窗校验、幂等返回、单聊双方行/群成员行统一撤回、
 * 会话预览按 lastMessageId 回写、无 clientMsgId 时按内容+时间窗兜底匹配。
 */
class RecallMessageServiceTest {

    private FriendChatMessageRepository messages;
    private UserConversationRepository conversations;
    private GroupService groupService;
    private MessageDtoMapper mapper;
    private ImEventBus imEventBus;
    private RecallMessageService service;

    @BeforeEach
    void setUp() {
        messages = mock(FriendChatMessageRepository.class);
        conversations = mock(UserConversationRepository.class);
        groupService = mock(GroupService.class);
        mapper = mock(MessageDtoMapper.class);
        imEventBus = mock(ImEventBus.class);
        service = new RecallMessageService(messages, conversations, groupService, mapper, imEventBus);
    }

    @Test
    void recallMissingMessageIsNotFound() {
        when(messages.findById(1)).thenReturn(Optional.empty());
        assertEquals(404, assertThrows(BusinessException.class, () -> service.recall(3, 1)).getCode());
    }

    @Test
    void recallRejectsOthersMessage() {
        FriendChatMessage message = row(1, 3, 5, "hi");
        message.setSenderId(9);
        when(messages.findById(1)).thenReturn(Optional.of(message));

        assertEquals(403, assertThrows(BusinessException.class, () -> service.recall(3, 1)).getCode());
        verify(messages, never()).saveAll(any());
    }

    @Test
    void recallAlreadyRecalledIsIdempotent() {
        FriendChatMessage message = row(1, 3, 5, "hi");
        message.setIsRecall(true);
        MessageDTO dto = new MessageDTO();
        when(messages.findById(1)).thenReturn(Optional.of(message));
        when(mapper.toDto(message)).thenReturn(dto);

        assertSame(dto, service.recall(3, 1));
        verify(messages, never()).saveAll(any());
        verify(imEventBus, never()).pushRecall(any(), any());
    }

    @Test
    void recallSingleChatMarksBothRowsAndRewritesPreview() {
        FriendChatMessage message = row(11, 3, 5, "hi");
        message.setClientMsgId("c1");
        FriendChatMessage peer = row(12, 3, 5, "hi");
        peer.setClientMsgId("c1");
        when(messages.findById(11)).thenReturn(Optional.of(message));
        when(messages.findBySenderIdAndClientMsgId(3, "c1")).thenReturn(List.of(message, peer));
        UserConversation conversation = new UserConversation();
        conversation.setId(10);
        conversation.setLastMessageId(11);
        when(conversations.findByLastMessageIdIn(Set.of(11, 12))).thenReturn(List.of(conversation));
        MessageDTO dto = new MessageDTO();
        when(mapper.toDto(message)).thenReturn(dto);

        assertSame(dto, service.recall(3, 11));

        assertTrue(message.getIsRecall());
        assertTrue(peer.getIsRecall());
        assertEquals("已撤回", conversation.getLastMessageContent());
        verify(conversations).save(conversation);
        verify(imEventBus).pushRecall(List.of(3, 5), "c1");
    }

    @Test
    void recallGroupMessageNotifiesAllMembersAndFiltersFallbackRows() {
        FriendChatMessage message = row(1, 3, 0, "hi");
        message.setGroupId(10);
        FriendChatMessage sameGroup = row(2, 3, 0, "hi");
        sameGroup.setGroupId(10);
        sameGroup.setSendTime(message.getSendTime());
        FriendChatMessage otherGroup = row(3, 3, 0, "hi");
        otherGroup.setGroupId(11);
        otherGroup.setSendTime(message.getSendTime());
        FriendChatMessage tooOld = row(4, 3, 0, "hi");
        tooOld.setGroupId(10);
        tooOld.setSendTime(message.getSendTime().minusMinutes(1));
        when(messages.findById(1)).thenReturn(Optional.of(message));
        when(messages.findBySenderIdAndReceiverIdAndMessageContent(3, 0, "hi"))
                .thenReturn(List.of(sameGroup, otherGroup, tooOld));
        when(groupService.memberIds(10)).thenReturn(Set.of(3, 5));
        when(conversations.findByLastMessageIdIn(any())).thenReturn(List.of());
        when(mapper.toDto(message)).thenReturn(new MessageDTO());

        service.recall(3, 1);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<FriendChatMessage>> saved = ArgumentCaptor.forClass(List.class);
        verify(messages).saveAll(saved.capture());
        assertEquals(Set.of(1, 2), saved.getValue().stream().map(FriendChatMessage::getId).collect(java.util.stream.Collectors.toSet()));
        assertTrue(sameGroup.getIsRecall());
        org.junit.jupiter.api.Assertions.assertFalse(otherGroup.getIsRecall());
        org.junit.jupiter.api.Assertions.assertFalse(tooOld.getIsRecall());
        verify(imEventBus).pushRecall(any(), any());
    }

    private static FriendChatMessage row(int id, int senderId, int receiverId, String content) {
        FriendChatMessage message = new FriendChatMessage();
        message.setId(id);
        message.setSenderId(senderId);
        message.setReceiverId(receiverId);
        message.setMessageContent(content);
        message.setMessageType(1);
        message.setSendTime(LocalDateTime.now());
        message.setIsRecall(false);
        return message;
    }
}
