package com.typinggame.chat.service.application;

import com.typinggame.chat.entity.ChatAttachment;
import com.typinggame.chat.entity.ChatGroup;
import com.typinggame.chat.entity.ChatGroupMember;
import com.typinggame.chat.entity.UserConversation;
import com.typinggame.chat.repository.ChatAttachmentRepository;
import com.typinggame.chat.repository.ChatGroupMemberRepository;
import com.typinggame.chat.repository.ChatGroupRepository;
import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.SystemNotificationRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.repository.UserStickerRepository;
import com.typinggame.chat.support.storage.ChatFileStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 账号注销清理：删除本用户名下会话/通知/表情/附件，并把留在他人会话中的本人消息匿名化。
 *
 * <p>不硬删他人会话中的消息：单聊与群聊采用「每用户一份消息副本」，删除本人副本即可；
 * 对方副本仅把发送者与正文替换为占位内容，保证对方会话时间线完整且不保留已注销用户的内容。</p>
 */
@Service
public class AccountDataDeletionService {

    /** 发送者已注销时的正文占位，长度远小于 message_content(1000)。 */
    static final String DELETED_USER_PLACEHOLDER = "[该用户已注销]";
    private static final Logger log = LoggerFactory.getLogger(AccountDataDeletionService.class);

    private final UserConversationRepository conversationRepository;
    private final FriendChatMessageRepository messageRepository;
    private final SystemNotificationRepository notificationRepository;
    private final UserStickerRepository stickerRepository;
    private final ChatAttachmentRepository attachmentRepository;
    private final ChatGroupRepository groupRepository;
    private final ChatGroupMemberRepository groupMemberRepository;
    private final ChatFileStore fileStore;

    public AccountDataDeletionService(UserConversationRepository conversationRepository,
                                      FriendChatMessageRepository messageRepository,
                                      SystemNotificationRepository notificationRepository,
                                      UserStickerRepository stickerRepository,
                                      ChatAttachmentRepository attachmentRepository,
                                      ChatGroupRepository groupRepository,
                                      ChatGroupMemberRepository groupMemberRepository,
                                      ChatFileStore fileStore) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.notificationRepository = notificationRepository;
        this.stickerRepository = stickerRepository;
        this.attachmentRepository = attachmentRepository;
        this.groupRepository = groupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.fileStore = fileStore;
    }

    /**
     * 幂等清理指定用户全部聊天数据。附件磁盘文件为尽力删除，不因单文件失败回滚数据库清理。
     *
     * @return 是否处理过该用户（目前恒为 true，便于编排方统一判定）
     */
    @Transactional
    public boolean deleteUserData(Integer userId) {
        if (userId == null) {
            return false;
        }
        // 1. 通知与自定义表情（先删引用，避免附件删后残留悬空表情）
        notificationRepository.deleteByUserId(userId);
        stickerRepository.deleteByUserId(userId);

        // 2. 附件元数据与磁盘文件
        List<ChatAttachment> attachments = attachmentRepository.findByOwnerId(userId);
        for (ChatAttachment attachment : attachments) {
            fileStore.deleteQuietly(attachment.getStoredName());
        }
        attachmentRepository.deleteByOwnerId(userId);

        // 3. 群主处理：有继任者则转让，否则解散群（成员、会话、消息一并清理）
        for (ChatGroup group : groupRepository.findByOwnerId(userId)) {
            List<ChatGroupMember> members = groupMemberRepository.findByGroupIdOrderByRoleAscJoinTimeAsc(group.getId());
            ChatGroupMember successor = members.stream()
                    .filter(member -> !userId.equals(member.getUserId()))
                    .findFirst()
                    .orElse(null);
            if (successor != null) {
                group.setOwnerId(successor.getUserId());
                groupRepository.save(group);
            } else {
                conversationRepository.deleteByGroupId(group.getId());
                messageRepository.deleteByGroupId(group.getId());
                groupMemberRepository.deleteByGroupId(group.getId());
                groupRepository.delete(group);
            }
        }

        // 4. 本人会话副本：先删消息再删会话，避免残留不可达消息
        List<UserConversation> conversations = conversationRepository.findByUserId(userId);
        if (!conversations.isEmpty()) {
            List<Integer> conversationIds = conversations.stream().map(UserConversation::getId).toList();
            messageRepository.deleteByConversationIds(conversationIds);
            conversationRepository.deleteByUserId(userId);
        }

        // 5. 他人会话中的本人消息匿名化（此时本人副本已删除，只会命中对方副本）
        int anonymized = messageRepository.anonymizeBySenderId(userId, DELETED_USER_PLACEHOLDER);

        // 6. 群成员关系最后清理（群转让/解散逻辑依赖成员列表）
        groupMemberRepository.deleteByUserId(userId);
        log.info("账号注销已清理 chat 数据, userId={}, 附件数={}, 匿名化消息数={}",
                userId, attachments.size(), anonymized);
        return true;
    }
}
