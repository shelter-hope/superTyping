package com.typinggame.ai.dto;

import lombok.Builder;
import lombok.Data;

import java.util.Date;

/**
 * AI 聊天消息条目（GET /api/v1/ai/conversations/{id}/messages 出参元素）。
 * errorMsg 不出站：失败消息前端仅按 success=false 展示占位，不暴露内部错误细节。
 */
@Data
@Builder
public class AiChatMessageItemDTO {

    private Integer messageId;

    /** 消息角色：1=用户，2=助手（与 message_role 字段枚举一致）。 */
    private Integer messageRole;

    private String content;

    private Date sendTime;

    /** 发送/生成是否成功。 */
    private Boolean success;
}
