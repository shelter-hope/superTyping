package com.typinggame.ai.service;

import com.typinggame.ai.repository.AiChatMessageRepository;
import com.typinggame.ai.repository.AiConversationRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 账号注销清理：先删消息再删会话，空用户直接返回，保证幂等且不产生悬挂引用。
 */
class AccountDataDeletionServiceTest {

    private final AiChatMessageRepository messageRepository = mock(AiChatMessageRepository.class);
    private final AiConversationRepository conversationRepository = mock(AiConversationRepository.class);
    private final AccountDataDeletionService service =
            new AccountDataDeletionService(messageRepository, conversationRepository);

    @Test
    void deletesMessagesBeforeConversations() {
        assertTrue(service.deleteUserData(7));

        var order = inOrder(messageRepository, conversationRepository);
        order.verify(messageRepository).deleteByUserId(7);
        order.verify(conversationRepository).deleteByUserId(7);
    }

    @Test
    void nullUserIsIgnored() {
        assertFalse(service.deleteUserData(null));

        verifyNoInteractions(messageRepository, conversationRepository);
    }
}
