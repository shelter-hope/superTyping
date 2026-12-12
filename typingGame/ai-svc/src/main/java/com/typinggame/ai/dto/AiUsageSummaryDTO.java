package com.typinggame.ai.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * AI 用量汇总：items 为按日聚合明细，total* 供后台概览直接展示。
 * totalEstimatedCost 为空表示区间内没有任何可计价调用（全部用量未知或未配置单价）。
 */
public record AiUsageSummaryDTO(
        int days,
        List<AiUsageDailyDTO> items,
        long totalCalls,
        long totalServedCalls,
        long totalUnknownUsageCalls,
        long totalUnpricedCalls,
        long totalInputTokens,
        long totalOutputTokens,
        BigDecimal totalEstimatedCost) {
}
