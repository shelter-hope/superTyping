package com.typinggame.ai.service;

import com.typinggame.dto.ai.AiChatRequestDTO;
import com.typinggame.dto.ai.AiChatResponseDTO;

/**
 * 领域服务接口。
 */
public interface AiChatService {
    AiChatResponseDTO chat(Integer userId, AiChatRequestDTO request);

    /**
     * 删除本人 AI 会话及其历史消息。
     * 用于隐私权利中的会话删除；非本人或不存在统一按 404 处理，避免泄露他人会话是否存在。
     */
    void deleteConversation(Integer userId, Integer conversationId);
}