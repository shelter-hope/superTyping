package com.typinggame.ai.service.impl;

import com.typinggame.ai.dto.AiConversationItemDTO;
import com.typinggame.ai.entity.AiChatMessage;
import com.typinggame.ai.entity.AiConversation;
import com.typinggame.ai.repository.AiChatMessageRepository;
import com.typinggame.ai.repository.AiConversationRepository;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.common.PageResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 会话查询服务单测：分页防御（400）、越权/缺失会话 404、实体→DTO 字段映射。
 */
@ExtendWith(MockitoExtension.class)
class AiConversationQueryServiceImplTest {

    @Mock
    private AiConversationRepository conversationRepository;

    @Mock
    private AiChatMessageRepository messageRepository;

    @InjectMocks
    private AiConversationQueryServiceImpl queryService;

    private AiConversation conversation(int id, String title, boolean top) {
        AiConversation entity = new AiConversation();
        entity.setId(id);
        entity.setUserId(7);
        entity.setAiRobotId(1);
        entity.setConversationTitle(title);
        entity.setLastMessageTime(new Date(1_700_000_000_000L));
        entity.setIsTop(top);
        return entity;
    }

    @Test
    void mapsConversationPageFields() {
        when(conversationRepository.findByUserIdOrderByIsTopDescLastMessageTimeDesc(eq(7), any()))
                .thenReturn(new PageImpl<>(List.of(conversation(1, "第一问", true)), PageRequest.of(0, 20), 1));

        PageResponse<AiConversationItemDTO> page = queryService.listConversations(7, 1, 20);

        assertThat(page.getTotal()).isEqualTo(1);
        assertThat(page.getPage()).isEqualTo(1);
        assertThat(page.getPageSize()).isEqualTo(20);
        assertThat(page.getItems()).hasSize(1);
        assertThat(page.getItems().get(0).getConversationId()).isEqualTo(1);
        assertThat(page.getItems().get(0).getTitle()).isEqualTo("第一问");
        assertThat(page.getItems().get(0).getIsTop()).isTrue();
    }

    @Test
    void rejectsInvalidPagingBeforeTouchingRepositories() {
        assertThatThrownBy(() -> queryService.listConversations(7, 0, 20))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(400);
        assertThatThrownBy(() -> queryService.listConversations(7, 1, 0))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> queryService.listConversations(7, 1, 101))
                .isInstanceOf(BusinessException.class);
        verifyNoInteractions(conversationRepository, messageRepository);
    }

    @Test
    void messagesOfMissingOrForeignConversationReturn404() {
        when(conversationRepository.findByIdAndUserId(9, 7)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> queryService.listMessages(7, 9, 1, 50))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getCode())
                .isEqualTo(404);
        // 归属校验失败时不得触碰消息仓储（防越权探测的第一道闸在会话查询）
        verifyNoInteractions(messageRepository);
    }

    @Test
    void mapsMessagePageFieldsInDescendingOrder() {
        when(conversationRepository.findByIdAndUserId(3, 7)).thenReturn(Optional.of(conversation(3, "历史", false)));
        AiChatMessage message = new AiChatMessage();
        message.setId(11);
        message.setMessageRole(2);
        message.setMessageContent("回复内容");
        message.setSendTime(new Date(1_700_000_100_000L));
        message.setIsSuccess(Boolean.TRUE);
        when(messageRepository.findPageByConversation_IdOrderBySendTimeDesc(eq(3), any()))
                .thenReturn(new PageImpl<>(List.of(message), PageRequest.of(0, 50), 1));

        var page = queryService.listMessages(7, 3, 1, 50);

        assertThat(page.getTotal()).isEqualTo(1);
        assertThat(page.getItems().get(0).getMessageId()).isEqualTo(11);
        assertThat(page.getItems().get(0).getMessageRole()).isEqualTo(2);
        assertThat(page.getItems().get(0).getContent()).isEqualTo("回复内容");
        assertThat(page.getItems().get(0).getSuccess()).isTrue();
    }
}
