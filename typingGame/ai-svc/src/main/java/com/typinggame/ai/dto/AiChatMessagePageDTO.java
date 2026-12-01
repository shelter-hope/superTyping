package com.typinggame.ai.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * AI 聊天消息分页响应（GET /api/v1/ai/conversations/{id}/messages）。
 * 按 sendTime 倒序取页（最近消息在前），前端展示前自行反转成正序时间流。
 */
@Data
@Builder
public class AiChatMessagePageDTO {

    private List<AiChatMessageItemDTO> items;

    private long total;

    private int page;

    private int pageSize;
}
