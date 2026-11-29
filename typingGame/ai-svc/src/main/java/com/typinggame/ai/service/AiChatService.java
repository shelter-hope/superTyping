package com.typinggame.ai.service;

import com.typinggame.dto.ai.AiChatRequestDTO;
import com.typinggame.dto.ai.AiChatResponseDTO;

/**
 * 领域服务接口。
 */
public interface AiChatService {
    AiChatResponseDTO chat(Integer userId, AiChatRequestDTO request);
}