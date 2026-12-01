package com.typinggame.chat.service.application;

import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.entity.UserConversation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 会话设置领域服务：会话级免打扰开关。
 * 仅会话行归属人可改（findByIdAndUserId 即 ACL）；免打扰只影响客户端提醒
 * 与红点展示，不改变服务端未读计数口径。
 */
@Service
public class ConversationSettingService {
    private final UserConversationRepository userConversationRepository;

    public ConversationSettingService(UserConversationRepository userConversationRepository) {
        this.userConversationRepository = userConversationRepository;
    }

    /** 设置会话免打扰；值未变化时不写库。 */
    @Transactional
    public boolean setMute(Integer userId, Integer conversationId, boolean mute) {
        UserConversation conversation = userConversationRepository.findByIdAndUserId(conversationId, userId)
                .orElseThrow(() -> new IllegalArgumentException("会话不存在"));
        if (!Boolean.valueOf(mute).equals(conversation.getIsMute())) {
            conversation.setIsMute(mute);
            userConversationRepository.save(conversation);
        }
        return true;
    }
}
