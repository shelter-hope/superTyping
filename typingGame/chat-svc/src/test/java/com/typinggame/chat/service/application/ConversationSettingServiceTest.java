package com.typinggame.chat.service.application;

import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.entity.UserConversation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 会话免打扰单测：归属校验、幂等跳写。 */
@ExtendWith(MockitoExtension.class)
class ConversationSettingServiceTest {

    @Mock private UserConversationRepository userConversationRepository;

    @Test
    void setsMuteOnOwnConversation() {
        UserConversation conversation = new UserConversation();
        conversation.setId(10);
        conversation.setUserId(7);
        when(userConversationRepository.findByIdAndUserId(10, 7)).thenReturn(Optional.of(conversation));

        assertTrue(new ConversationSettingService(userConversationRepository).setMute(7, 10, true));
        assertTrue(conversation.getIsMute());
        verify(userConversationRepository).save(conversation);
    }

    @Test
    void rejectsForeignConversation() {
        when(userConversationRepository.findByIdAndUserId(10, 9)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> new ConversationSettingService(userConversationRepository).setMute(9, 10, true));
        verify(userConversationRepository, never()).save(any());
    }

    @Test
    void sameValueSkipsWrite() {
        UserConversation conversation = new UserConversation();
        conversation.setIsMute(true);
        when(userConversationRepository.findByIdAndUserId(10, 7)).thenReturn(Optional.of(conversation));

        new ConversationSettingService(userConversationRepository).setMute(7, 10, true);
        verify(userConversationRepository, never()).save(any());
    }
}
