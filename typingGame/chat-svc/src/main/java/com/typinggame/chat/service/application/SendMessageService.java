package com.typinggame.chat.service.application;

import com.typinggame.chat.service.friends.CanMessageGuard;
import com.typinggame.chat.service.im.ImEventBus;
import com.typinggame.chat.service.im.MessagePolicy;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.service.ChatAttachmentService;
import com.typinggame.dto.message.MessageDTO;
import com.typinggame.chat.entity.ChatAttachment;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.enums.ReadStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.IntSupplier;

/**
 * 消息落库领域服务：单聊双写收发双方会话视图、群聊每成员一行（receiver_id=0 哨兵）、
 * clientMsgId 幂等、会话内 serverSeq 取号。
 * 并发取号撞号由唯一键 uk_friend_chat_message_conv_seq 兜底，事务整体重试。
 */
@Service
public class SendMessageService {
    /** seq 撞号重试上限：冲突说明并发方已推进序号，重读 max+1 即可收敛。 */
    private static final int SEQ_CONFLICT_RETRIES = 3;
    /** @提及名单上限：含 all 与去重后的用户ID总数。 */
    private static final int MAX_MENTIONS = 200;
    /** 引用快照截断长度，与 friend_chat_message.quote_preview 列宽一致。 */
    private static final int QUOTE_PREVIEW_MAX = 200;

    private final FriendChatMessageRepository friendChatMessageRepository;
    private final CanMessageGuard canMessageGuard;
    private final ChatAttachmentService chatAttachmentService;
    private final ConversationSupport conversationSupport;
    private final MessageDtoMapper messageDtoMapper;
    private final ImEventBus imEventBus;
    private final GroupService groupService;
    private final TransactionTemplate transactionTemplate;

    public SendMessageService(FriendChatMessageRepository friendChatMessageRepository,
                              CanMessageGuard canMessageGuard,
                              ChatAttachmentService chatAttachmentService,
                              ConversationSupport conversationSupport,
                              MessageDtoMapper messageDtoMapper,
                              ImEventBus imEventBus,
                              GroupService groupService,
                              TransactionTemplate transactionTemplate) {
        this.friendChatMessageRepository = friendChatMessageRepository;
        this.canMessageGuard = canMessageGuard;
        this.chatAttachmentService = chatAttachmentService;
        this.conversationSupport = conversationSupport;
        this.messageDtoMapper = messageDtoMapper;
        this.imEventBus = imEventBus;
        this.groupService = groupService;
        this.transactionTemplate = transactionTemplate;
    }

    public MessageDTO send(Integer senderId, Integer receiverId, String content, String type,
                           String clientMsgId, Integer quoteMessageId, IntSupplier unreadCount) {
        // 整个发送在单事务内完成；撞号时事务已回滚，重读序号后整体重试
        DataIntegrityViolationException conflict = null;
        for (int attempt = 0; attempt <= SEQ_CONFLICT_RETRIES; attempt++) {
            try {
                MessageDTO result = transactionTemplate.execute(status ->
                        doSend(senderId, receiverId, content, type, clientMsgId, quoteMessageId, unreadCount));
                if (result != null) {
                    return result;
                }
            } catch (DataIntegrityViolationException exception) {
                conflict = exception;
            }
        }
        throw conflict;
    }

    private MessageDTO doSend(Integer senderId, Integer receiverId, String content, String type,
                              String clientMsgId, Integer quoteMessageId, IntSupplier unreadCount) {
        int msgType = MessagePolicy.resolveType(type);
        String stored = MessageDtoMapper.normalizeContent(msgType, content);
        if (clientMsgId != null && !clientMsgId.isBlank()) {
            Optional<FriendChatMessage> existing =
                    friendChatMessageRepository.findFirstBySenderIdAndClientMsgId(senderId, clientMsgId);
            if (existing.isPresent()) {
                return messageDtoMapper.toDto(existing.get());
            }
        }
        canMessageGuard.assertCanMessage(senderId, receiverId);
        String quotePreview = resolveQuote(senderId, quoteMessageId);
        if (MessagePolicy.attachmentKind(msgType).isPresent()) {
            ChatAttachment attachment = chatAttachmentService.requireForSend(senderId, stored, msgType);
            stored = String.valueOf(attachment.getId());
        }

        UserConversation senderConv = conversationSupport.getOrCreate(senderId, receiverId);
        FriendChatMessage message = newRow(senderId, receiverId, stored, msgType, senderConv.getId(), clientMsgId);
        applyQuote(message, quoteMessageId, quotePreview);
        friendChatMessageRepository.save(message);
        conversationSupport.updateLastMessage(senderConv, message);

        UserConversation receiverConv = conversationSupport.getOrCreate(receiverId, senderId);
        FriendChatMessage receiverMessage = newRow(senderId, receiverId, stored, msgType, receiverConv.getId(), clientMsgId);
        applyQuote(receiverMessage, quoteMessageId, quotePreview);
        friendChatMessageRepository.save(receiverMessage);
        conversationSupport.updateLastMessage(receiverConv, message);

        MessageDTO senderView = messageDtoMapper.toDto(message);
        MessageDTO receiverView = messageDtoMapper.toDto(receiverMessage);
        imEventBus.pushMessage(receiverId, receiverView);
        imEventBus.pushMessage(senderId, senderView);
        imEventBus.pushUnread(receiverId, unreadCount.getAsInt());
        return senderView;
    }

    /**
     * 群消息发送：每成员一行（receiver_id=0 哨兵、group_id 标识归属），
     * 每行按各自会话取 serverSeq；成员资料行由 GroupService 校验发言权与禁言。
     * unreadCountOf 提供各成员的全局未读总数（事务内读取，广播未读红点用）。
     */
    public MessageDTO sendGroupMessage(Integer senderId, Integer groupId, String content, String type,
                                       String clientMsgId, Integer quoteMessageId,
                                       List<Integer> mentionUserIds, boolean mentionAll,
                                       Function<Integer, Integer> unreadCountOf) {
        DataIntegrityViolationException conflict = null;
        for (int attempt = 0; attempt <= SEQ_CONFLICT_RETRIES; attempt++) {
            try {
                MessageDTO result = transactionTemplate.execute(status ->
                        doSendGroupMessage(senderId, groupId, content, type, clientMsgId, quoteMessageId,
                                mentionUserIds, mentionAll, unreadCountOf));
                if (result != null) {
                    return result;
                }
            } catch (DataIntegrityViolationException exception) {
                conflict = exception;
            }
        }
        throw conflict;
    }

    private MessageDTO doSendGroupMessage(Integer senderId, Integer groupId, String content, String type,
                                          String clientMsgId, Integer quoteMessageId,
                                          List<Integer> mentionUserIds, boolean mentionAll,
                                          Function<Integer, Integer> unreadCountOf) {
        int msgType = MessagePolicy.resolveType(type);
        String stored = MessageDtoMapper.normalizeContent(msgType, content);
        if (clientMsgId != null && !clientMsgId.isBlank()) {
            Optional<FriendChatMessage> existing =
                    friendChatMessageRepository.findFirstBySenderIdAndClientMsgId(senderId, clientMsgId);
            if (existing.isPresent()) {
                return messageDtoMapper.toDto(existing.get());
            }
        }
        groupService.assertCanSend(senderId, groupId);
        String mention = normalizeMentions(mentionUserIds, mentionAll);
        String quotePreview = resolveQuote(senderId, quoteMessageId);
        if (MessagePolicy.attachmentKind(msgType).isPresent()) {
            ChatAttachment attachment = chatAttachmentService.requireForSend(senderId, stored, msgType);
            stored = String.valueOf(attachment.getId());
        }

        Set<Integer> memberIds = groupService.memberIds(groupId);
        MessageDTO senderView = null;
        for (Integer memberId : memberIds) {
            UserConversation conversation = conversationSupport.getOrCreateGroup(memberId, groupId);
            FriendChatMessage row = newGroupRow(senderId, stored, msgType, conversation.getId(),
                    clientMsgId, groupId, mention);
            applyQuote(row, quoteMessageId, quotePreview);
            friendChatMessageRepository.save(row);
            conversationSupport.updateLastMessage(conversation, row);
            MessageDTO view = messageDtoMapper.toDto(row);
            imEventBus.pushMessage(memberId, view);
            imEventBus.pushUnread(memberId, unreadCountOf.apply(memberId));
            if (memberId.equals(senderId)) {
                senderView = view;
            }
        }
        return senderView;
    }

    /** 归一化 @ 名单：去重、截断、追加 all 标记；空名单返回 null 节省存储。 */
    private String normalizeMentions(List<Integer> mentionUserIds, boolean mentionAll) {        Set<String> values = new LinkedHashSet<>();
        if (mentionAll) {
            values.add("all");
        }
        if (mentionUserIds != null) {
            mentionUserIds.stream()
                    .filter(id -> id != null && id > 0)
                    .limit(MAX_MENTIONS)
                    .map(String::valueOf)
                    .forEach(values::add);
        }
        if (values.isEmpty()) {
            return null;
        }
        return String.join(",", values);
    }

    /**
     * 解析引用消息：群消息断言引用者是群成员，单聊断言引用者是收/发双方；
     * 快照预览不随被引用消息后续撤回联动（存引用时刻的文本）。
     */
    private String resolveQuote(Integer userId, Integer quoteMessageId) {
        if (quoteMessageId == null || quoteMessageId <= 0) {
            return null;
        }
        FriendChatMessage quoted = friendChatMessageRepository.findById(quoteMessageId)
                .orElseThrow(() -> new IllegalArgumentException("引用的消息不存在"));
        if (quoted.getGroupId() != null) {
            groupService.assertMember(userId, quoted.getGroupId());
        } else if (!userId.equals(quoted.getSenderId()) && !userId.equals(quoted.getReceiverId())) {
            throw new IllegalArgumentException("引用的消息不存在");
        }
        String preview = MessageDtoMapper.preview(quoted);
        return preview.length() > QUOTE_PREVIEW_MAX ? preview.substring(0, QUOTE_PREVIEW_MAX) : preview;
    }

    /** 引用字段落库：quoteMessageId 无效时两字段均不写，保持普通消息语义。 */
    private static void applyQuote(FriendChatMessage row, Integer quoteMessageId, String quotePreview) {
        if (quoteMessageId != null && quoteMessageId > 0) {
            row.setQuoteMessageId(quoteMessageId);
            row.setQuotePreview(quotePreview);
        }
    }

    /** 系统私信：同样受会话内 seq 唯一键保护，撞号时事务整体重试。 */
    public MessageDTO sendSystemNotice(Integer userId, String content, IntSupplier unreadCount) {
        MessagePolicy.requireContent(content);
        DataIntegrityViolationException conflict = null;
        for (int attempt = 0; attempt <= SEQ_CONFLICT_RETRIES; attempt++) {
            try {
                MessageDTO result = transactionTemplate.execute(status ->
                        doSendSystemNotice(userId, content, unreadCount));
                if (result != null) {
                    return result;
                }
            } catch (DataIntegrityViolationException exception) {
                conflict = exception;
            }
        }
        throw conflict;
    }

    private MessageDTO doSendSystemNotice(Integer userId, String content, IntSupplier unreadCount) {
        UserConversation conversation = conversationSupport.getOrCreate(userId, userId);
        FriendChatMessage message = newRow(userId, userId, content, MessagePolicy.TYPE_SYSTEM, conversation.getId(), null);
        friendChatMessageRepository.save(message);
        conversationSupport.updateLastMessage(conversation, message);
        MessageDTO dto = messageDtoMapper.toDto(message);
        imEventBus.pushMessage(userId, dto);
        imEventBus.pushUnread(userId, unreadCount.getAsInt());
        return dto;
    }

    private FriendChatMessage newRow(Integer senderId, Integer receiverId, String content, int msgType,
                                     Integer conversationId, String clientMsgId) {
        FriendChatMessage message = new FriendChatMessage();
        message.setSenderId(senderId);
        message.setReceiverId(receiverId);
        message.setMessageContent(content);
        message.setMessageType(msgType);
        message.setReadStatus(ReadStatus.UNREAD.getCode());
        message.setSendTime(LocalDateTime.now());
        message.setConversationId(conversationId);
        message.setClientMsgId(clientMsgId);
        message.setServerSeq(friendChatMessageRepository.maxServerSeq(conversationId) + 1);
        return message;
    }

    /** 群消息行：receiver_id 固定 0 哨兵，group_id 表达归属；@名单随行落库。 */
    private FriendChatMessage newGroupRow(Integer senderId, String content, int msgType,
                                          Integer conversationId, String clientMsgId,
                                          Integer groupId, String mentionUserIds) {
        FriendChatMessage message = newRow(senderId, 0, content, msgType, conversationId, clientMsgId);
        message.setGroupId(groupId);
        message.setMentionUserIds(mentionUserIds);
        return message;
    }
}
