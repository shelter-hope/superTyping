package com.typinggame.ai.repository;

import java.math.BigDecimal;
import java.sql.Date;

/**
 * 按自然日 + 供应商 + 模型聚合的 AI 用量行（原生查询投影）。
 * 字段口径：unknownUsageCalls = 供应商未返回 token 的调用数；unpricedCalls = 有 token 但未配置单价。
 */
public interface AiUsageDailyRow {

    Date getUsageDay();

    String getProvider();

    String getModel();

    long getCalls();

    long getServedCalls();

    long getUnknownUsageCalls();

    long getUnpricedCalls();

    long getInputTokens();

    long getOutputTokens();

    BigDecimal getEstimatedCost();
}
