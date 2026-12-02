package com.typinggame.chat.entity;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Comment;
import java.time.LocalDateTime;

/**
 * 用户好友对话会话表
 */
@Data
@Entity
@Table(name = "user_conversation")
public class UserConversation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Integer id;

    @Column(name = "user_id", nullable = false)
    @Comment("当前用户ID")
    private Integer userId;

    @Column(name = "target_user_id", nullable = false)
    @Comment("对话的好友用户ID")
    private Integer targetUserId;

    @Column(name = "last_message_id")
    @Comment("最后一条消息ID")
    private Integer lastMessageId;

    @Column(name = "last_message_content", length = 500)
    @Comment("最后一条消息内容 用于会话列表预览")
    private String lastMessageContent;

    @Column(name = "last_message_time")
    @Comment("最后一条消息发送时间")
    private LocalDateTime lastMessageTime;

    @Column(name = "unread_count", nullable = false, columnDefinition = "INT DEFAULT 0")
    @Comment("未读消息数")
    private Integer unreadCount = 0;

    @Column(name = "is_top", nullable = false, columnDefinition = "TINYINT(1) DEFAULT 0")
    @Comment("是否置顶 0-否 1-是")
    private Boolean isTop = false;

    @Column(name = "is_mute", nullable = false, columnDefinition = "TINYINT(1) DEFAULT 0")
    @Comment("是否静音 0-否 1-是")
    private Boolean isMute = false;

    /**
     * 会话类型 1-单聊 2-群聊；群聊行 target_user_id 存 -groupId（负数编码，不与正数用户ID冲突）。
     * 列类型由 V4 迁移统一为 INT，与 Integer 映射一致（原 tinyint 会触发 ddl-auto=validate 失败）。
     */
    @Column(name = "conv_type", nullable = false)
    @Comment("会话类型 1-单聊 2-群聊")
    private Integer convType = 1;

    @Column(name = "group_id")
    @Comment("群聊会话所属群ID 单聊为NULL")
    private Integer groupId;

    @Column(name = "has_mention", nullable = false, columnDefinition = "TINYINT(1) DEFAULT 0")
    @Comment("是否有@我未读消息 0-否 1-是")
    private Boolean hasMention = false;

    @Column(name = "create_time", insertable = true, updatable = false, columnDefinition = "DATETIME DEFAULT CURRENT_TIMESTAMP")
    @Comment("会话创建时间")
    @CreationTimestamp
    private LocalDateTime createTime;

    @Column(name = "update_time", insertable = false, updatable = true, columnDefinition = "DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP")
    @Comment("会话更新时间")
    @CreationTimestamp
    private LocalDateTime updateTime;


}