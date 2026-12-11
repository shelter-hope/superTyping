package com.typinggame.ai.service;

import com.typinggame.ai.repository.AiChatMessageRepository;
import com.typinggame.ai.repository.AiConversationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RetentionCleanupServiceTest {

    private AiChatMessageRepository messageRepository;
    private AiConversationRepository conversationRepository;
    private RetentionCleanupService service;

    @BeforeEach
    void setUp() {
        messageRepository = mock(AiChatMessageRepository.class);
        conversationRepository = mock(AiConversationRepository.class);
        service = new RetentionCleanupService(messageRepository, conversationRepository);
        ReflectionTestUtils.setField(service, "conversationRetentionDays", 180L);
    }

    @Test
    void dryRunOnlyCounts() {
        ReflectionTestUtils.setField(service, "dryRun", true);
        when(messageRepository.countByConversation_UpdateTimeBefore(any())).thenReturn(7L);
        when(conversationRepository.countByUpdateTimeBefore(any())).thenReturn(2L);

        assertThat(service.cleanup()).isEqualTo(9L);

        verify(messageRepository, never()).deleteByConversationUpdateTimeBefore(any());
        verify(conversationRepository, never()).deleteByUpdateTimeBefore(any());
    }

    @Test
    void realRunDeletesMessagesBeforeConversations() {
        ReflectionTestUtils.setField(service, "dryRun", false);
        when(messageRepository.deleteByConversationUpdateTimeBefore(any())).thenReturn(7);
        when(conversationRepository.deleteByUpdateTimeBefore(any())).thenReturn(2);

        assertThat(service.cleanup()).isEqualTo(9L);

        InOrder order = inOrder(messageRepository, conversationRepository);
        order.verify(messageRepository).deleteByConversationUpdateTimeBefore(any());
        order.verify(conversationRepository).deleteByUpdateTimeBefore(any());
    }
}
