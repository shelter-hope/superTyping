package com.typinggame.chat.service.application;

import com.typinggame.chat.service.ChatAttachmentService;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.service.im.MessagePolicy;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.dto.message.MessageDTO;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * 消息转发领域服务：把已有消息复制转发到好友单聊或群聊。
 * 转发前校验可读性（单聊收发双方 / 群聊成员）；系统与已撤回消息禁止转发；
 * 他人附件转发时经 ChatAttachmentService.copyFor 复制元数据行归属到转发者，
 * 附件新消息以新 clientMsgId 落库，引用字段不随转发携带。
 */
@Service
public class ForwardService {
    private final FriendChatMessageRepository friendChatMessageRepository;
    private final GroupService groupService;
    private final ChatAttachmentService chatAttachmentService;
    private final SendMessageService sendMessageService;
    private final NotificationQueryService notificationQueryService;

    public ForwardService(FriendChatMessageRepository friendChatMessageRepository,
                          GroupService groupService,
                          ChatAttachmentService chatAttachmentService,
                          SendMessageService sendMessageService,
                          NotificationQueryService notificationQueryService) {
        this.friendChatMessageRepository = friendChatMessageRepository;
        this.groupService = groupService;
        this.chatAttachmentService = chatAttachmentService;
        this.sendMessageService = sendMessageService;
        this.notificationQueryService = notificationQueryService;
    }

    /**
     * 转发消息：targetUserId（好友单聊）与 targetGroupId（群聊）二选一，
     * 返回转发者在目标会话的发送视图。
     */
    public MessageDTO forward(Integer userId, Integer messageId, Integer targetUserId, Integer targetGroupId) {
        boolean hasUserTarget = targetUserId != null && targetUserId > 0;
        boolean hasGroupTarget = targetGroupId != null && targetGroupId > 0;
        if (hasUserTarget == hasGroupTarget) {
            throw new IllegalArgumentException("转发目标必须为好友或群聊之一");
        }
        FriendChatMessage source = friendChatMessageRepository.findById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("消息不存在"));
        assertReadable(userId, source);
        int msgType = source.getMessageType() == null ? MessagePolicy.TYPE_TEXT : source.getMessageType();
        if (msgType == MessagePolicy.TYPE_SYSTEM || Boolean.TRUE.equals(source.getIsRecall())) {
            throw new IllegalArgumentException("该消息不能转发");
        }
        String content = source.getMessageContent();
        // 附件消息且非本人上传：复制附件元数据归属到转发者，消息内容替换为新附件ID
        if (MessagePolicy.attachmentKind(msgType).isPresent() && !userId.equals(source.getSenderId())) {
            content = String.valueOf(chatAttachmentService.copyFor(
                    userId, parseAttachmentId(content), msgType));
        }
        String type = MessagePolicy.typeName(msgType, false);
        String clientMsgId = UUID.randomUUID().toString();
        return hasGroupTarget
                ? sendMessageService.sendGroupMessage(userId, targetGroupId, content, type, clientMsgId, null,
                        null, false, notificationQueryService::getUnreadCount)
                : sendMessageService.send(userId, targetUserId, content, type, clientMsgId, null,
                        () -> notificationQueryService.getUnreadCount(targetUserId));
    }

    /** 可读性即转发权限：群消息要求在群，单聊要求为收发双方。 */
    private void assertReadable(Integer userId, FriendChatMessage source) {
        if (source.getGroupId() != null) {
            groupService.assertMember(userId, source.getGroupId());
            return;
        }
        if (!userId.equals(source.getSenderId()) && !userId.equals(source.getReceiverId())) {
            throw new IllegalArgumentException("消息不存在");
        }
    }

    private static Integer parseAttachmentId(String content) {
        try {
            return Integer.parseInt(content.trim());
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("附件无效");
        }
    }
}
