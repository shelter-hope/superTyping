package com.typinggame.chat.service.application;

import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.support.client.UserProfileClient;
import com.typinggame.dto.message.MessageDTO;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.UserConversation;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 领域服务接口。
 */
@Service
public class ConversationQueryService {
    private final UserConversationRepository userConversationRepository;
    private final FriendChatMessageRepository friendChatMessageRepository;
    private final UserProfileClient userProfileClient;
    private final MessageDtoMapper messageDtoMapper;

    public ConversationQueryService(UserConversationRepository userConversationRepository,
                                    FriendChatMessageRepository friendChatMessageRepository,
                                    UserProfileClient userProfileClient,
                                    MessageDtoMapper messageDtoMapper) {
        this.userConversationRepository = userConversationRepository;
        this.friendChatMessageRepository = friendChatMessageRepository;
        this.userProfileClient = userProfileClient;
        this.messageDtoMapper = messageDtoMapper;
    }

    public List<MessageDTO> getConversations(Integer userId) {
        List<UserConversation> conversations = userConversationRepository.findByUserId(userId);
        return conversations.stream().map(conversation -> {
            UserProfileDTO otherUser = userProfileClient.fetchProfile(conversation.getTargetUserId());
            if (otherUser != null) {
                MessageDTO messageDTO = new MessageDTO();
                messageDTO.setId(conversation.getLastMessageId());
                messageDTO.setConversationId(conversation.getId());
                messageDTO.setSenderId(otherUser.getUserId());
                messageDTO.setSenderName(displayName(otherUser));
                messageDTO.setSenderAvatar(otherUser.getAvatar());
                messageDTO.setReceiverId(userId);
                messageDTO.setReceiverName("current user");
                messageDTO.setContent(conversation.getLastMessageContent());
                messageDTO.setSendTime(conversation.getLastMessageTime());
                messageDTO.setUnreadCount(conversation.getUnreadCount());
                messageDTO.setIsRead(conversation.getUnreadCount() == 0);
                messageDTO.setType("friend");
                return messageDTO;
            }
            return null;
        }).filter(Objects::nonNull).collect(Collectors.toList());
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
        int size = Math.max(1, Math.min(50, limit));
        List<FriendChatMessage> messages = beforeId == null
                ? friendChatMessageRepository.findByConversationIdOrderBySendTimeDesc(
                conversationOpt.get().getId(), PageRequest.of(0, size))
                : friendChatMessageRepository.findByConversationIdAndIdLessThanOrderByIdDesc(
                conversationOpt.get().getId(), beforeId, PageRequest.of(0, size));
        return messages.stream().map(messageDtoMapper::toDto).collect(Collectors.toList());
    }

    /** 展示名优先用昵称，昵称为空时回退登录名。 */
    private static String displayName(UserProfileDTO profile) {
        String nickname = profile.getNickname();
        return nickname == null || nickname.isBlank() ? profile.getUsername() : nickname;
    }
}
