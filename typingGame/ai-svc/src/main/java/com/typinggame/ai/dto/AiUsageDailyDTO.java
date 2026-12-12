package com.typinggame.ai.dto;

import java.math.BigDecimal;

/**
 * 单个「自然日 + 供应商 + 模型」的 AI 用量行。
 * estimatedCost 为空表示该组有调用未定价；unknownUsageCalls 表示供应商未返回 token 的次数。
 */
public record AiUsageDailyDTO(
        String usageDay,
        String provider,
        String model,
        long calls,
        long servedCalls,
        long unknownUsageCalls,
        long unpricedCalls,
        long inputTokens,
        long outputTokens,
        BigDecimal estimatedCost) {
}
