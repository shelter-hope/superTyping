package com.typinggame.ai.service;

import com.typinggame.dto.ai.AiTrainingSummaryDTO;

/**
 * 领域服务接口。
 */
public interface AiService {
    AiTrainingSummaryDTO getTrainingSummary(Integer userId);
}