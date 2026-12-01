package com.typinggame.chat.service.application;

import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.chat.repository.UserConversationRepository;
import org.springframework.stereotype.Component;

/**
 * 会话行读写支撑：单聊与群聊会话的创建/预览更新统一入口。
 * 群会话行 target_user_id 采用 -groupId 负数编码（与正数用户ID永不冲突），
 * 既有 uk_user_conversation_user_target 唯一键继续守护两类会话的创建幂等。
 */
@Component
public class ConversationSupport {
    /** user_conversation.conv_type 取值。 */
    public static final int CONV_SINGLE = 1;
    public static final int CONV_GROUP = 2;

    private final UserConversationRepository userConversationRepository;

    public ConversationSupport(UserConversationRepository userConversationRepository) {
        this.userConversationRepository = userConversationRepository;
    }

    public UserConversation getOrCreate(Integer userId, Integer targetUserId) {
        return userConversationRepository.findByUserIdAndTargetUserId(userId, targetUserId)
                .orElseGet(() -> {
                    UserConversation conversation = new UserConversation();
                    conversation.setUserId(userId);
                    conversation.setTargetUserId(targetUserId);
                    conversation.setConvType(CONV_SINGLE);
                    conversation.setUnreadCount(0);
                    userConversationRepository.save(conversation);
                    return conversation;
                });
    }

    /** 获取或创建群会话行（target_user_id = -groupId）。 */
    public UserConversation getOrCreateGroup(Integer userId, Integer groupId) {
        return userConversationRepository.findByUserIdAndGroupId(userId, groupId)
                .orElseGet(() -> {
                    UserConversation conversation = new UserConversation();
                    conversation.setUserId(userId);
                    conversation.setTargetUserId(-groupId);
                    conversation.setConvType(CONV_GROUP);
                    conversation.setGroupId(groupId);
                    conversation.setUnreadCount(0);
                    conversation.setHasMention(false);
                    userConversationRepository.save(conversation);
                    return conversation;
                });
    }

    /**
     * 刷新会话预览与未读计数。未读口径统一为「非本人发送的消息」：
     * 单聊场景旧逻辑等价（自己的行里 receiver=自己），群消息（receiver=0）由此正确计数。
     * 群消息且 @名单包含会话归属人或含 all 时，标记 has_mention 红点。
     */
    public void updateLastMessage(UserConversation conversation, FriendChatMessage message) {
        conversation.setLastMessageId(message.getId());
        conversation.setLastMessageContent(MessageDtoMapper.preview(message));
        conversation.setLastMessageTime(message.getSendTime());
        boolean selfAddressed = message.getSenderId() != null && message.getSenderId().equals(message.getReceiverId());
        // 系统私信（sender=receiver=本人）沿用旧行为计入未读；其余按「非本人发送」口径
        boolean incoming = selfAddressed || !conversation.getUserId().equals(message.getSenderId());
        if (incoming) {
            conversation.setUnreadCount(conversation.getUnreadCount() + 1);
            if (mentions(conversation.getUserId(), message.getMentionUserIds())) {
                conversation.setHasMention(true);
            }
        }
        userConversationRepository.save(conversation);
    }

    /** @名单是否命中指定用户；名单含 all 表示命中所有人。 */
    public static boolean mentions(Integer userId, String mentionUserIds) {
        if (mentionUserIds == null || mentionUserIds.isBlank()) {
            return false;
        }
        for (String part : mentionUserIds.split(",")) {
            String value = part.trim();
            if ("all".equals(value) || value.equals(String.valueOf(userId))) {
                return true;
            }
        }
        return false;
    }
}
