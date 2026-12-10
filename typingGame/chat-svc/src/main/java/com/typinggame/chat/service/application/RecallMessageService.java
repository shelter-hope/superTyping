package com.typinggame.chat.service.application;

import com.typinggame.chat.service.im.ImEventBus;
import com.typinggame.chat.service.im.MessagePolicy;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.message.MessageDTO;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.UserConversation;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 消息撤回领域服务：发送者本人 + 时间窗内可撤回，单聊撤双方行、群聊撤全体成员行；
 * 会话预览按 lastMessageId 精确回写，避免按收发双方猜测会话行。
 */
@Service
public class RecallMessageService {
    private final FriendChatMessageRepository friendChatMessageRepository;
    private final UserConversationRepository userConversationRepository;
    private final GroupService groupService;
    private final MessageDtoMapper messageDtoMapper;
    private final ImEventBus imEventBus;

    public RecallMessageService(FriendChatMessageRepository friendChatMessageRepository,
                                UserConversationRepository userConversationRepository,
                                GroupService groupService,
                                MessageDtoMapper messageDtoMapper,
                                ImEventBus imEventBus) {
        this.friendChatMessageRepository = friendChatMessageRepository;
        this.userConversationRepository = userConversationRepository;
        this.groupService = groupService;
        this.messageDtoMapper = messageDtoMapper;
        this.imEventBus = imEventBus;
    }

    @Transactional
    public MessageDTO recall(Integer userId, Integer messageId) {
        FriendChatMessage message = friendChatMessageRepository.findById(messageId)
                .orElseThrow(() -> BusinessException.notFound("消息不存在"));
        if (!userId.equals(message.getSenderId())) {
            throw BusinessException.forbidden("只能撤回自己的消息");
        }
        if (Boolean.TRUE.equals(message.getIsRecall())) {
            return messageDtoMapper.toDto(message);
        }
        LocalDateTime sentAt = message.getSendTime();
        if (sentAt == null || LocalDateTime.now().isAfter(sentAt.plusMinutes(MessagePolicy.RECALL_MINUTES))) {
            throw BusinessException.badRequest("已超过撤回时间");
        }
        List<FriendChatMessage> rows = peerRows(message);
        LocalDateTime now = LocalDateTime.now();
        for (FriendChatMessage row : rows) {
            row.setIsRecall(true);
            row.setRecallTime(now);
        }
        friendChatMessageRepository.saveAll(rows);
        Set<Integer> recalledIds = rows.stream().map(FriendChatMessage::getId).collect(Collectors.toSet());
        // 命中撤回行的会话预览统一按 lastMessageId 回写（单聊/群聊通用）
        for (UserConversation conversation : userConversationRepository.findByLastMessageIdIn(recalledIds)) {
            conversation.setLastMessageContent("已撤回");
            userConversationRepository.save(conversation);
        }
        imEventBus.pushRecall(notifyTargets(message), message.getClientMsgId());
        return messageDtoMapper.toDto(message);
    }

    /** 撤回广播目标：单聊通知收发双方，群聊通知全体在线成员。 */
    private List<Integer> notifyTargets(FriendChatMessage message) {
        if (message.getGroupId() != null) {
            return List.copyOf(groupService.memberIds(message.getGroupId()));
        }
        return List.of(message.getSenderId(), message.getReceiverId());
    }

    private List<FriendChatMessage> peerRows(FriendChatMessage message) {
        if (message.getClientMsgId() != null && !message.getClientMsgId().isBlank()) {
            List<FriendChatMessage> rows = friendChatMessageRepository.findBySenderIdAndClientMsgId(
                    message.getSenderId(), message.getClientMsgId());
            if (!rows.isEmpty()) {
                return rows;
            }
        }
        LocalDateTime from = message.getSendTime().minusSeconds(2);
        LocalDateTime to = message.getSendTime().plusSeconds(2);
        List<FriendChatMessage> rows = new ArrayList<>(friendChatMessageRepository
                .findBySenderIdAndReceiverIdAndMessageContent(
                        message.getSenderId(), message.getReceiverId(), message.getMessageContent())
                .stream()
                // 群消息兜底匹配必须限定同一群，避免误撤其他群内容相同的消息
                .filter(row -> Objects.equals(row.getGroupId(), message.getGroupId()))
                .filter(row -> row.getSendTime() != null
                        && !row.getSendTime().isBefore(from)
                        && !row.getSendTime().isAfter(to))
                .toList());
        if (rows.stream().noneMatch(row -> row.getId().equals(message.getId()))) {
            rows.add(message);
        }
        return rows;
    }
}
