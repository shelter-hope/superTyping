package com.typinggame.ai.service.impl;

import com.typinggame.ai.dto.AiUsageDailyDTO;
import com.typinggame.ai.dto.AiUsageSummaryDTO;
import com.typinggame.ai.repository.AiUsageDailyRow;
import com.typinggame.ai.repository.AiUsageRecordRepository;
import com.typinggame.ai.service.AiUsageQueryService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

/**
 * 用量聚合查询：明细聚合下推到数据库，本类只做 DTO 映射与区间合计。
 * 日期口径按 Asia/Shanghai 自然日，与配额统计保持一致。
 */
@Service
public class AiUsageQueryServiceImpl implements AiUsageQueryService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final int MAX_DAYS = 90;

    private final AiUsageRecordRepository repository;

    public AiUsageQueryServiceImpl(AiUsageRecordRepository repository) {
        this.repository = repository;
    }

    @Override
    public AiUsageSummaryDTO dailyUsage(int days) {
        int window = Math.min(MAX_DAYS, Math.max(1, days));
        LocalDateTime since = LocalDate.now(ZONE).minusDays(window - 1L).atStartOfDay();
        List<AiUsageDailyDTO> items = repository.aggregateDaily(since).stream()
                .map(AiUsageQueryServiceImpl::toDto)
                .toList();

        long calls = items.stream().mapToLong(AiUsageDailyDTO::calls).sum();
        long servedCalls = items.stream().mapToLong(AiUsageDailyDTO::servedCalls).sum();
        long unknownUsageCalls = items.stream().mapToLong(AiUsageDailyDTO::unknownUsageCalls).sum();
        long unpricedCalls = items.stream().mapToLong(AiUsageDailyDTO::unpricedCalls).sum();
        long inputTokens = items.stream().mapToLong(AiUsageDailyDTO::inputTokens).sum();
        long outputTokens = items.stream().mapToLong(AiUsageDailyDTO::outputTokens).sum();
        BigDecimal totalCost = items.stream()
                .map(AiUsageDailyDTO::estimatedCost)
                .filter(Objects::nonNull)
                .reduce(BigDecimal::add)
                .map(cost -> cost.setScale(6, RoundingMode.HALF_UP))
                .orElse(null);

        return new AiUsageSummaryDTO(window, items, calls, servedCalls, unknownUsageCalls, unpricedCalls,
                inputTokens, outputTokens, totalCost);
    }

    private static AiUsageDailyDTO toDto(AiUsageDailyRow row) {
        String day = row.getUsageDay() == null ? null : row.getUsageDay().toLocalDate().toString();
        return new AiUsageDailyDTO(day, row.getProvider(), row.getModel(), row.getCalls(),
                row.getServedCalls(), row.getUnknownUsageCalls(), row.getUnpricedCalls(),
                row.getInputTokens(), row.getOutputTokens(), row.getEstimatedCost());
    }
}
