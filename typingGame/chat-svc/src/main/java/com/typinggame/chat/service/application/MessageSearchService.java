package com.typinggame.chat.service.application;

import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.dto.message.MessageDTO;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 消息搜索领域服务：全局关键词搜索 + 会话内锚点定位（around）。
 * 搜索范围限定本人全部会话行（会话归属即 ACL）；around 以锚点消息为中心
 * 取前后窗口，供前端滚动定位与关键词高亮。
 */
@Service
public class MessageSearchService {
    /** 单次搜索返回上限。 */
    private static final int MAX_LIMIT = 50;
    /** around 窗口默认与上限。 */
    private static final int DEFAULT_CONTEXT = 10;

    private final FriendChatMessageRepository friendChatMessageRepository;
    private final UserConversationRepository userConversationRepository;
    private final MessageDtoMapper messageDtoMapper;

    public MessageSearchService(FriendChatMessageRepository friendChatMessageRepository,
                                UserConversationRepository userConversationRepository,
                                MessageDtoMapper messageDtoMapper) {
        this.friendChatMessageRepository = friendChatMessageRepository;
        this.userConversationRepository = userConversationRepository;
        this.messageDtoMapper = messageDtoMapper;
    }

    /** 全局搜索：按发送时间倒序返回本人会话内命中的消息（已撤回的不参与匹配）。 */
    public List<MessageDTO> search(Integer userId, String keyword, Integer limit) {
        String trimmed = keyword == null ? "" : keyword.trim();
        if (trimmed.isEmpty()) {
            return List.of();
        }
        List<Integer> conversationIds = userConversationRepository.findByUserId(userId).stream()
                .map(UserConversation::getId)
                .toList();
        if (conversationIds.isEmpty()) {
            return List.of();
        }
        int size = Math.min(Math.max(limit == null || limit < 1 ? MAX_LIMIT : limit, 1), MAX_LIMIT);
        return friendChatMessageRepository
                .searchInConversations(conversationIds, "%" + escapeLike(trimmed) + "%", PageRequest.of(0, size))
                .stream()
                .map(messageDtoMapper::toDto)
                .toList();
    }

    /** 锚点上下文窗口：锚点前 before 条 + 锚点 + 锚点后 after 条，按时间正序返回。 */
    public List<MessageDTO> around(Integer userId, Integer conversationId, Integer messageId,
                                   Integer before, Integer after) {
        userConversationRepository.findByIdAndUserId(conversationId, userId)
                .orElseThrow(() -> new IllegalArgumentException("会话不存在"));
        FriendChatMessage anchor = friendChatMessageRepository.findById(messageId)
                .filter(message -> message.getConversationId().equals(conversationId))
                .orElseThrow(() -> new IllegalArgumentException("消息不存在"));
        int beforeSize = clampContext(before);
        int afterSize = clampContext(after);
        List<FriendChatMessage> beforeRows = new ArrayList<>(friendChatMessageRepository
                .findByConversationIdAndIdLessThanOrderByIdDesc(conversationId, anchor.getId(),
                        PageRequest.of(0, beforeSize)));
        Collections.reverse(beforeRows);
        List<FriendChatMessage> afterRows = friendChatMessageRepository
                .findByConversationIdAndIdGreaterThanOrderByIdAsc(conversationId, anchor.getId(),
                        PageRequest.of(0, afterSize));

        List<MessageDTO> window = new ArrayList<>(beforeRows.size() + afterRows.size() + 1);
        beforeRows.forEach(row -> window.add(messageDtoMapper.toDto(row)));
        window.add(messageDtoMapper.toDto(anchor));
        afterRows.forEach(row -> window.add(messageDtoMapper.toDto(row)));
        return window;
    }

    private static int clampContext(Integer value) {
        if (value == null || value < 1) {
            return DEFAULT_CONTEXT;
        }
        return Math.min(value, MAX_LIMIT);
    }

    /** 转义 LIKE 通配符，避免用户输入 % _ 干扰匹配语义。 */
    private static String escapeLike(String keyword) {
        return keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
