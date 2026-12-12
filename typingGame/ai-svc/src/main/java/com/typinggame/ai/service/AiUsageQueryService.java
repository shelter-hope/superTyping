package com.typinggame.ai.service;

import com.typinggame.ai.dto.AiUsageSummaryDTO;

/**
 * AI 用量查询：按自然日 + 供应商 + 模型聚合调用次数、token 与预估费用。
 */
public interface AiUsageQueryService {

    /** @param days 统计最近 N 个自然日（含今天），超界会被夹到 1–90 */
    AiUsageSummaryDTO dailyUsage(int days);
}
