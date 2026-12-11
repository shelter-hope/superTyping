package com.typinggame.chat.service.application;

import com.typinggame.chat.service.im.MessagePolicy;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.SystemNotificationRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.dto.message.MessageDTO;
import com.typinggame.chat.entity.UserConversation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 领域服务接口。
 */
@Service
public class NotificationQueryService {
    private final FriendChatMessageRepository friendChatMessageRepository;
    private final SystemNotificationRepository systemNotificationRepository;
    private final UserConversationRepository userConversationRepository;
    private final MessageDtoMapper messageDtoMapper;

    public NotificationQueryService(FriendChatMessageRepository friendChatMessageRepository,
                                    SystemNotificationRepository systemNotificationRepository,
                                    UserConversationRepository userConversationRepository,
                                    MessageDtoMapper messageDtoMapper) {
        this.friendChatMessageRepository = friendChatMessageRepository;
        this.systemNotificationRepository = systemNotificationRepository;
        this.userConversationRepository = userConversationRepository;
        this.messageDtoMapper = messageDtoMapper;
    }

    public Integer getUnreadCount(Integer userId) {
        int conversationUnread = userConversationRepository.findByUserId(userId).stream()
                .map(UserConversation::getUnreadCount)
                .filter(Objects::nonNull)
                .mapToInt(Integer::intValue)
                .sum();
        long notificationUnread = systemNotificationRepository.countByUserIdAndIsRead(userId, false);
        return conversationUnread + (int) notificationUnread;
    }

    public List<MessageDTO> getSystemMessages(Integer userId) {
        List<MessageDTO> result = new ArrayList<>();
        friendChatMessageRepository.findByReceiverIdAndMessageTypeOrderBySendTimeDesc(userId, MessagePolicy.TYPE_SYSTEM)
                .forEach(m -> result.add(messageDtoMapper.toDto(m)));
        friendChatMessageRepository.findByReceiverIdAndMessageTypeOrderBySendTimeDesc(userId, MessagePolicy.TYPE_EMOJI)
                .stream()
                .filter(m -> m.getSenderId().equals(m.getReceiverId()))
                .forEach(m -> result.add(messageDtoMapper.toDto(m)));
        LocalDateTime now = LocalDateTime.now();
        systemNotificationRepository.findByUserIdOrderBySendTimeDesc(userId).stream()
                .filter(n -> n.getExpireTime() == null || n.getExpireTime().isAfter(now))
                .forEach(n -> result.add(messageDtoMapper.notificationToDto(n)));
        result.sort(Comparator.comparing(MessageDTO::getSendTime, Comparator.nullsLast(Comparator.reverseOrder())));
        return dedupe(result);
    }

    /**
     * 合并列表去重：通知按「类型+内容+发送时刻」收敛重复投放，消息按 clientMsgId 幂等键收敛，
     * 无幂等键时退化为主键；保证同一业务事件在系统/好友/游戏事件合并视图中只出现一次。
     */
    private static List<MessageDTO> dedupe(List<MessageDTO> items) {
        Set<String> seen = new HashSet<>();
        List<MessageDTO> unique = new ArrayList<>(items.size());
        for (MessageDTO dto : items) {
            if (seen.add(dedupeKey(dto))) {
                unique.add(dto);
            }
        }
        return unique;
    }

    private static String dedupeKey(MessageDTO dto) {
        if (MessageDtoMapper.NOTIFICATION_TYPE.equals(dto.getType())) {
            return "notification|" + dto.getNotificationType() + "|" + dto.getContent() + "|" + dto.getSendTime();
        }
        if (dto.getClientMsgId() != null && !dto.getClientMsgId().isBlank()) {
            return "message|" + dto.getSenderId() + "|" + dto.getClientMsgId();
        }
        return "message|" + dto.getId();
    }

    @Transactional
    public boolean markNotificationAsRead(Integer userId, Integer notificationId) {
        return systemNotificationRepository.findByIdAndUserId(notificationId, userId).map(n -> {
            if (!Boolean.TRUE.equals(n.getIsRead())) {
                n.setIsRead(true);
                n.setReadTime(LocalDateTime.now());
                systemNotificationRepository.save(n);
            }
            return true;
        }).orElse(false);
    }

    /** 通知中心「全部已读」的通知部分：返回实际置读行数，0 表示本就无未读。 */
    @Transactional
    public int markAllNotificationsAsRead(Integer userId) {
        return systemNotificationRepository.markAllRead(userId, LocalDateTime.now());
    }
}
