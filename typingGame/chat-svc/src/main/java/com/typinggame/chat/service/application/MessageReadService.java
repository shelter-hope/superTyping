package com.typinggame.chat.service.application;

import com.typinggame.chat.service.im.ImEventBus;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.enums.ReadStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntSupplier;
import java.util.stream.Collectors;

/**
 * 领域服务接口。
 */
@Service
public class MessageReadService {
    private final FriendChatMessageRepository friendChatMessageRepository;
    private final UserConversationRepository userConversationRepository;
    private final ImEventBus imEventBus;

    public MessageReadService(FriendChatMessageRepository friendChatMessageRepository,
                              UserConversationRepository userConversationRepository,
                              ImEventBus imEventBus) {
        this.friendChatMessageRepository = friendChatMessageRepository;
        this.userConversationRepository = userConversationRepository;
        this.imEventBus = imEventBus;
    }

    @Transactional
    public boolean markMessageAsRead(Integer userId, Integer messageId) {
        Optional<FriendChatMessage> messageOptional = friendChatMessageRepository.findById(messageId);
        if (messageOptional.isEmpty()) {
            return false;
        }
        FriendChatMessage message = messageOptional.get();
        // 会话行归属即权限：群消息行 receiver_id=0 哨兵，不能再用 receiver 比对。
        // 系统私信/自助表情是「自己发给自己」，必须允许标记，否则通知永远读不掉。
        boolean owns = userConversationRepository.findByIdAndUserId(message.getConversationId(), userId).isPresent();
        boolean selfAddressed = Objects.equals(message.getSenderId(), message.getReceiverId());
        if (!owns || (Objects.equals(userId, message.getSenderId()) && !selfAddressed)) {
            return false;
        }
        if (Objects.equals(message.getReadStatus(), ReadStatus.READ.getCode())) {
            return false;
        }
        message.setReadStatus(ReadStatus.READ.getCode());
        friendChatMessageRepository.save(message);
        userConversationRepository.findByIdAndUserId(message.getConversationId(), userId).ifPresent(conv -> {
            if (conv.getUnreadCount() > 0) {
                conv.setUnreadCount(conv.getUnreadCount() - 1);
                userConversationRepository.save(conv);
            }
        });
        return true;
    }

    @Transactional
    public void markAllAsRead(Integer userId) {
        // 全量已读改为按会话清零：单聊与群聊统一「非本人发送」口径，覆盖 receiver_id=0 的群消息行
        for (UserConversation conv : userConversationRepository.findByUserId(userId)) {
            markConversationRead(userId, conv.getId(), null);
        }
    }

    /** 标记整个会话已读：清未读计数、has_mention，并推送最新未读总数。 */
    @Transactional
    public void markConversationRead(Integer userId, Integer conversationId, IntSupplier unreadCount) {
        Optional<UserConversation> convOpt = userConversationRepository.findByIdAndUserId(conversationId, userId);
        if (convOpt.isEmpty()) {
            return;
        }
        List<FriendChatMessage> unread = friendChatMessageRepository
                .findByConversationIdAndReadStatus(conversationId, ReadStatus.UNREAD.getCode()).stream()
                // 不标记本人发出的消息，但自发自收（系统私信）必须计入可读范围
                .filter(message -> !Objects.equals(userId, message.getSenderId())
                        || Objects.equals(message.getSenderId(), message.getReceiverId()))
                .collect(Collectors.toList());
        if (!unread.isEmpty()) {
            LocalDateTime now = LocalDateTime.now();
            for (FriendChatMessage message : unread) {
                message.setReadStatus(ReadStatus.READ.getCode());
                message.setReadTime(now);
            }
            friendChatMessageRepository.saveAll(unread);
        }
        UserConversation conv = convOpt.get();
        conv.setUnreadCount(0);
        conv.setHasMention(false);
        userConversationRepository.save(conv);
        if (unreadCount != null) {
            imEventBus.pushUnread(userId, unreadCount.getAsInt());
        }
    }

    /**
     * 系统私信/自助表情全部已读：这类消息自发自收，不在「非本人发送」口径内，
     * 需单独批量置读；返回实际置读行数，并按需推送最新未读总数。
     */
    @Transactional
    public int markAllSelfAddressedMessagesAsRead(Integer userId, IntSupplier unreadCount) {
        List<FriendChatMessage> unread = friendChatMessageRepository
                .findBySenderIdAndReceiverIdAndReadStatus(userId, userId, ReadStatus.UNREAD.getCode());
        if (unread.isEmpty()) {
            return 0;
        }
        LocalDateTime now = LocalDateTime.now();
        for (FriendChatMessage message : unread) {
            message.setReadStatus(ReadStatus.READ.getCode());
            message.setReadTime(now);
        }
        friendChatMessageRepository.saveAll(unread);
        userConversationRepository.findByUserIdAndTargetUserId(userId, userId).ifPresent(conv -> {
            conv.setUnreadCount(0);
            userConversationRepository.save(conv);
        });
        if (unreadCount != null) {
            imEventBus.pushUnread(userId, unreadCount.getAsInt());
        }
        return unread.size();
    }

    @Transactional
    public void markAsReadByFriend(Integer userId, Integer friendId, IntSupplier unreadCount) {
        Optional<UserConversation> convOpt =
                userConversationRepository.findByUserIdAndTargetUserId(userId, friendId);
        if (convOpt.isEmpty()) {
            return;
        }
        Integer conversationId = convOpt.get().getId();
        Integer friendConversationId = userConversationRepository.findByUserIdAndTargetUserId(friendId, userId)
                .map(UserConversation::getId)
                .orElse(null);
        List<FriendChatMessage> unread = friendChatMessageRepository
                .findByReceiverIdAndReadStatus(userId, ReadStatus.UNREAD.getCode()).stream()
                .filter(m -> conversationId.equals(m.getConversationId())
                        || (friendConversationId != null && friendConversationId.equals(m.getConversationId())))
                .collect(Collectors.toList());
        if (!unread.isEmpty()) {
            LocalDateTime now = LocalDateTime.now();
            for (FriendChatMessage message : unread) {
                message.setReadStatus(ReadStatus.READ.getCode());
                message.setReadTime(now);
            }
            friendChatMessageRepository.saveAll(unread);
        }
        int count = friendChatMessageRepository
                .countByConversationIdAndSenderIdNotAndReadStatus(
                        conversationId, userId, ReadStatus.UNREAD.getCode());
        UserConversation conv = convOpt.get();
        conv.setUnreadCount(count);
        userConversationRepository.save(conv);
        if (!unread.isEmpty()) {
            imEventBus.pushRead(friendId, userId);
        }
        imEventBus.pushUnread(userId, unreadCount.getAsInt());
    }

    public boolean deleteMessage(Integer userId, Integer messageId) {
        Optional<FriendChatMessage> messageOptional = friendChatMessageRepository.findById(messageId);
        if (messageOptional.isEmpty()) {
            return false;
        }
        FriendChatMessage message = messageOptional.get();
        // 单聊/群聊统一按「会话行归属 + 发送者本人」判定删除权限
        boolean owns = userConversationRepository.findByIdAndUserId(message.getConversationId(), userId).isPresent();
        if (!owns && !Objects.equals(userId, message.getSenderId())) {
            return false;
        }
        friendChatMessageRepository.delete(message);
        return true;
    }
}
