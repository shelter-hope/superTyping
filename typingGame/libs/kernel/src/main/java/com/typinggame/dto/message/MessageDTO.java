package com.typinggame.dto.message;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 消息DTO
 */
@Data
public class MessageDTO {
    private Integer id;
    private Integer senderId;
    private String senderName;
    private String senderAvatar; // Add avatar
    private Integer receiverId; // 接受者ID
    private String receiverName; // 接受者名字
    private String content; // 内容
    private LocalDateTime sendTime; // 发送时间
    private Boolean isRead; // 是否已读
    private String type;  // 类型 好友之间/管理员/系统 各有自己的类型
    /** 系统通知子类型：1-好友申请 2-系统公告 3-游戏奖励 4-任务提醒 5-异常通知；非通知消息为 null */
    private Integer notificationType;
    
    // For conversation list
    private Integer conversationId;
    private Integer unreadCount;
    private String clientMsgId;
    private Integer serverSeq;
    private Boolean recalled;
    private String attachmentName;
    private String attachmentMediaType;
    private Long attachmentSize;

    // 群聊 / 引用 / @提及扩展字段
    private Integer conversationType; // 1-单聊 2-群聊
    private Integer groupId;          // 群消息所属群ID；单聊为null
    private String groupName;         // 群会话列表场景填充群名
    private Boolean hasMention;       // 群会话场景：是否有@我的未读
    private Boolean isMute;           // 会话免打扰标记（会话列表场景）
    private Integer quoteMessageId;   // 引用回复指向的消息ID
    private String quotePreview;      // 被引用内容快照
    private String mentionUserIds;    // 被@用户ID逗号分隔，含all表示@全体
}
