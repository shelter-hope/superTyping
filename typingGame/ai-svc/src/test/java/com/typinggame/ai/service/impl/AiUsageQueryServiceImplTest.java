package com.typinggame.ai.service.impl;

import com.typinggame.ai.dto.AiUsageSummaryDTO;
import com.typinggame.ai.repository.AiUsageDailyRow;
import com.typinggame.ai.repository.AiUsageRecordRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AiUsageQueryServiceImplTest {

    @Test
    void aggregatesRowsAndSumsKnownCost() {
        AiUsageRecordRepository repository = mock(AiUsageRecordRepository.class);
        when(repository.aggregateDaily(any())).thenReturn(List.of(
                row("2026-12-11", "openai", "deepseek-chat", 3, 3, 0, 0, 1500, 300, new BigDecimal("0.010000")),
                row("2026-12-10", "openai", "deepseek-chat", 2, 2, 2, 0, 0, 0, null),
                row("2026-12-11", "none", null, 1, 0, 1, 0, 0, 0, null)));
        AiUsageQueryServiceImpl service = new AiUsageQueryServiceImpl(repository);

        AiUsageSummaryDTO summary = service.dailyUsage(7);

        assertThat(summary.days()).isEqualTo(7);
        assertThat(summary.items()).hasSize(3);
        assertThat(summary.items().get(0).usageDay()).isEqualTo("2026-12-11");
        assertThat(summary.totalCalls()).isEqualTo(6);
        assertThat(summary.totalServedCalls()).isEqualTo(5);
        assertThat(summary.totalUnknownUsageCalls()).isEqualTo(3);
        assertThat(summary.totalInputTokens()).isEqualTo(1500);
        assertThat(summary.totalOutputTokens()).isEqualTo(300);
        assertThat(summary.totalEstimatedCost()).isEqualByComparingTo("0.010000");
    }

    @Test
    void clampsWindowAndReturnsNullCostWhenNothingPriced() {
        AiUsageRecordRepository repository = mock(AiUsageRecordRepository.class);
        when(repository.aggregateDaily(any())).thenReturn(List.of());
        AiUsageQueryServiceImpl service = new AiUsageQueryServiceImpl(repository);

        AiUsageSummaryDTO summary = service.dailyUsage(1000);

        assertThat(summary.days()).isEqualTo(90);
        assertThat(summary.items()).isEmpty();
        assertThat(summary.totalEstimatedCost()).isNull();
    }

    private static AiUsageDailyRow row(String day, String provider, String model, long calls, long served,
                                       long unknownUsage, long unpriced, long inputTokens, long outputTokens,
                                       BigDecimal cost) {
        LocalDate localDate = LocalDate.parse(day);
        return new AiUsageDailyRow() {
            @Override
            public Date getUsageDay() {
                return Date.valueOf(localDate);
            }

            @Override
            public String getProvider() {
                return provider;
            }

            @Override
            public String getModel() {
                return model;
            }

            @Override
            public long getCalls() {
                return calls;
            }

            @Override
            public long getServedCalls() {
                return served;
            }

            @Override
            public long getUnknownUsageCalls() {
                return unknownUsage;
            }

            @Override
            public long getUnpricedCalls() {
                return unpriced;
            }

            @Override
            public long getInputTokens() {
                return inputTokens;
            }

            @Override
            public long getOutputTokens() {
                return outputTokens;
            }

            @Override
            public BigDecimal getEstimatedCost() {
                return cost;
            }
        };
    }
}
