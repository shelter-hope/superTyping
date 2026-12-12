package com.typinggame.ai.service;

import com.typinggame.ai.dto.AiChatMessageItemDTO;
import com.typinggame.ai.dto.AiConversationItemDTO;
import com.typinggame.dto.common.PageResponse;

/**
 * AI 会话查询门面：会话列表分页与历史消息分页（Phase 4-B AI 聊天应用的数据源）。
 * 边界：只读查询，不承载聊天副作用（写路径在 AiChatService）；
 * 鉴权前提：userId 来自认证上下文，服务层只信任该入参。
 */
public interface AiConversationQueryService {

    /** 当前用户的会话分页（置顶优先，最近消息倒序）。 */
    PageResponse<AiConversationItemDTO> listConversations(Integer userId, int page, int pageSize);

    /** 指定会话的历史消息分页（最近消息倒序）；会话不存在或不属于该用户一律 404（防越权探测）。 */
    PageResponse<AiChatMessageItemDTO> listMessages(Integer userId, Integer conversationId, int page, int pageSize);
}
