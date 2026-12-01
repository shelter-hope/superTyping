package com.typinggame.ai.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

/**
 * AI 会话分页响应（GET /api/v1/ai/conversations）。
 * 分页约定 page 从 1 开始；items 为当前页数据，total 为过滤后总数。
 */
@Data
@Builder
public class AiConversationPageDTO {

    private List<AiConversationItemDTO> items;

    private long total;

    private int page;

    private int pageSize;
}
