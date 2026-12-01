package com.typinggame.ai.dto;

import lombok.Builder;
import lombok.Data;

import java.util.Date;

/**
 * AI 会话列表条目（GET /api/v1/ai/conversations 出参元素）。
 * 只含启动台/会话切换所需字段，消息正文不入列表响应（避免列表接口拖大文本）。
 */
@Data
@Builder
public class AiConversationItemDTO {

    /** 会话 id（续聊与消息查询的定位键）。 */
    private Integer conversationId;

    /** 会话标题（首次发送内容截断生成）。 */
    private String title;

    /** 机器人 id（前端区分多机器人会话）。 */
    private Integer aiRobotId;

    /** 最近一条消息时间。 */
    private Date lastMessageTime;

    /** 是否置顶。 */
    private Boolean isTop;
}
