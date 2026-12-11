package com.typinggame.chat.service;

import com.typinggame.dto.message.MessageDTO;

import java.util.List;

/**
 * 领域服务接口。
 */
public interface MessageService {
    List<MessageDTO> getConversations(Integer userId);
    List<MessageDTO> getConversationMessages(Integer userId, Integer conversationId, Integer page, Integer size);
    List<MessageDTO> getMessages(Integer userId, Integer friendId, Integer offset);
    MessageDTO sendMessage(Integer senderId, Integer receiverId, String content, String type);
    MessageDTO sendMessage(Integer senderId, Integer receiverId, String content, String type, String clientMsgId);
    /** 单聊发送（带引用回复）：quoteMessageId 为被引用消息ID，非引用传 null。 */
    MessageDTO sendMessage(Integer senderId, Integer receiverId, String content, String type, String clientMsgId, Integer quoteMessageId);
    List<MessageDTO> getMessagesBefore(Integer userId, Integer friendId, Integer beforeId, int limit);
    /** 群聊历史分页：按会话行游标拉取。 */
    List<MessageDTO> getConversationMessagesBefore(Integer userId, Integer conversationId, Integer beforeId, int limit);
    /** 群消息发送：mentionUserIds 为被@成员ID，mentionAll 表示@全体；quoteMessageId 非引用传 null。 */
    MessageDTO sendGroupMessage(Integer senderId, Integer groupId, String content, String type,
                                String clientMsgId, Integer quoteMessageId, List<Integer> mentionUserIds, boolean mentionAll);
    MessageDTO sendSystemNotice(Integer userId, String content);
    boolean markMessageAsRead(Integer userId, Integer messageId);
    void markAllAsRead(Integer userId);
    void markAsReadByFriend(Integer userId, Integer friendId);
    /** 标记整个会话（单聊/群聊）已读。 */
    void markConversationRead(Integer userId, Integer conversationId);
    boolean deleteMessage(Integer userId, Integer messageId);
    MessageDTO recall(Integer userId, Integer messageId);
    Integer getUnreadCount(Integer userId);
    List<MessageDTO> getSystemMessages(Integer userId);
    boolean markNotificationAsRead(Integer userId, Integer notificationId);
    /** 通知中心「全部已读」：系统通知表与自发自收的系统私信一并置读，返回实际处理条数。 */
    int markAllSystemMessagesAsRead(Integer userId);
}
