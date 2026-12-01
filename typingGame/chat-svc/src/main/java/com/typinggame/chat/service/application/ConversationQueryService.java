package com.typinggame.chat.service.application;

import com.typinggame.chat.repository.ChatGroupRepository;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.support.client.UserProfileClient;
import com.typinggame.dto.message.MessageDTO;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.chat.entity.ChatGroup;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.UserConversation;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 会话与历史消息查询：单聊/群聊会话列表归一输出（复用 MessageDTO），
 * 群会话名称批量装载避免逐行查询。
 */
@Service
public class ConversationQueryService {
    private final UserConversationRepository userConversationRepository;
    private final FriendChatMessageRepository friendChatMessageRepository;
    private final UserProfileClient userProfileClient;
    private final ChatGroupRepository chatGroupRepository;
    private final MessageDtoMapper messageDtoMapper;

    public ConversationQueryService(UserConversationRepository userConversationRepository,
                                    FriendChatMessageRepository friendChatMessageRepository,
                                    UserProfileClient userProfileClient,
                                    ChatGroupRepository chatGroupRepository,
                                    MessageDtoMapper messageDtoMapper) {
        this.userConversationRepository = userConversationRepository;
        this.friendChatMessageRepository = friendChatMessageRepository;
        this.userProfileClient = userProfileClient;
        this.chatGroupRepository = chatGroupRepository;
        this.messageDtoMapper = messageDtoMapper;
    }

    public List<MessageDTO> getConversations(Integer userId) {
        List<UserConversation> conversations = userConversationRepository.findByUserId(userId);
        // 群会话群名批量装载，避免逐行查库
        List<Integer> groupIds = conversations.stream()
                .filter(c -> c.getGroupId() != null)
                .map(UserConversation::getGroupId)
                .toList();
        Map<Integer, ChatGroup> groups = chatGroupRepository.findAllById(groupIds).stream()
                .collect(Collectors.toMap(ChatGroup::getId, Function.identity()));
        return conversations.stream().map(conversation -> {
            if (conversation.getGroupId() != null) {
                ChatGroup group = groups.get(conversation.getGroupId());
                if (group == null) {
                    return null;
                }
                MessageDTO dto = baseConversationDto(conversation);
                dto.setSenderId(conversation.getUserId());
                dto.setSenderName(group.getName());
                dto.setReceiverId(conversation.getUserId());
                dto.setGroupId(group.getId());
                dto.setConversationType(ConversationSupport.CONV_GROUP);
                dto.setHasMention(Boolean.TRUE.equals(conversation.getHasMention()));
                dto.setIsMute(Boolean.TRUE.equals(conversation.getIsMute()));
                return dto;
            }
            UserProfileDTO otherUser = userProfileClient.fetchProfile(conversation.getTargetUserId());
            if (otherUser == null) {
                return null;
            }
            MessageDTO dto = baseConversationDto(conversation);
            dto.setSenderId(otherUser.getUserId());
            dto.setSenderName(displayName(otherUser));
            dto.setSenderAvatar(otherUser.getAvatar());
            dto.setReceiverId(userId);
            dto.setReceiverName("current user");
            dto.setConversationType(ConversationSupport.CONV_SINGLE);
            dto.setIsMute(Boolean.TRUE.equals(conversation.getIsMute()));
            return dto;
        }).filter(Objects::nonNull).collect(Collectors.toList());
    }

    /** 会话列表行公共字段：最近一条消息快照 + 未读。 */
    private MessageDTO baseConversationDto(UserConversation conversation) {
        MessageDTO messageDTO = new MessageDTO();
        messageDTO.setId(conversation.getLastMessageId());
        messageDTO.setConversationId(conversation.getId());
        messageDTO.setContent(conversation.getLastMessageContent());
        messageDTO.setSendTime(conversation.getLastMessageTime());
        messageDTO.setUnreadCount(conversation.getUnreadCount());
        messageDTO.setIsRead(conversation.getUnreadCount() == 0);
        messageDTO.setType("friend");
        return messageDTO;
    }

    public List<MessageDTO> getConversationMessages(Integer userId, Integer conversationId, Integer page, Integer size) {
        if (userConversationRepository.findByIdAndUserId(conversationId, userId).isEmpty()) {
            return new ArrayList<>();
        }
        Pageable pageable = PageRequest.of(page, size);
        List<FriendChatMessage> messages =
                friendChatMessageRepository.findByConversationIdOrderBySendTimeDesc(conversationId, pageable);
        return messages.stream().map(messageDtoMapper::toDto).collect(Collectors.toList());
    }

    public List<MessageDTO> getMessages(Integer userId, Integer friendId, Integer offset) {
        Optional<UserConversation> conversationOpt =
                userConversationRepository.findByUserIdAndTargetUserId(userId, friendId);
        if (conversationOpt.isEmpty()) {
            return new ArrayList<>();
        }
        Integer conversationId = conversationOpt.get().getId();
        int page = offset != null && offset >= 0 ? offset : 0;
        Pageable pageable = PageRequest.of(page, 20);
        List<FriendChatMessage> messages =
                friendChatMessageRepository.findByConversationIdOrderBySendTimeDesc(conversationId, pageable);
        return messages.stream().map(messageDtoMapper::toDto).collect(Collectors.toList());
    }

    public List<MessageDTO> getMessagesBefore(Integer userId, Integer friendId, Integer beforeId, int limit) {
        Optional<UserConversation> conversationOpt =
                userConversationRepository.findByUserIdAndTargetUserId(userId, friendId);
        if (conversationOpt.isEmpty()) {
            return List.of();
        }
        return messagesBefore(conversationOpt.get(), beforeId, limit);
    }

    /** 群聊历史分页：按会话行直接拉取（会话行归属即 ACL）。 */
    public List<MessageDTO> getConversationMessagesBefore(Integer userId, Integer conversationId,
                                                          Integer beforeId, int limit) {
        Optional<UserConversation> conversationOpt =
                userConversationRepository.findByIdAndUserId(conversationId, userId);
        if (conversationOpt.isEmpty()) {
            return List.of();
        }
        return messagesBefore(conversationOpt.get(), beforeId, limit);
    }

    private List<MessageDTO> messagesBefore(UserConversation conversation, Integer beforeId, int limit) {
        int size = Math.max(1, Math.min(50, limit));
        List<FriendChatMessage> messages = beforeId == null
                ? friendChatMessageRepository.findByConversationIdOrderBySendTimeDesc(
                conversation.getId(), PageRequest.of(0, size))
                : friendChatMessageRepository.findByConversationIdAndIdLessThanOrderByIdDesc(
                conversation.getId(), beforeId, PageRequest.of(0, size));
        return messages.stream().map(messageDtoMapper::toDto).collect(Collectors.toList());
    }

    /** 展示名优先用昵称，昵称为空时回退登录名。 */
    private static String displayName(UserProfileDTO profile) {
        String nickname = profile.getNickname();
        return nickname == null || nickname.isBlank() ? profile.getUsername() : nickname;
    }
}
