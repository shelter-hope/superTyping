package com.typinggame.ai.support.usage;

import com.typinggame.ai.config.AiLlmConfig;
import com.typinggame.ai.entity.AiUsageRecord;
import com.typinggame.ai.repository.AiUsageRecordRepository;
import com.typinggame.ai.support.ai.AiCompletionResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class AiUsageRecorderTest {

    private AiUsageRecordRepository repository;
    private AiLlmConfig.AiLlmProperties properties;
    private AiUsageRecorder recorder;

    @BeforeEach
    void setUp() {
        repository = mock(AiUsageRecordRepository.class);
        properties = new AiLlmConfig.AiLlmProperties();
        recorder = new AiUsageRecorder(repository, properties);
    }

    @Test
    void estimatesCostFromConfiguredPerMillionPrice() {
        AiLlmConfig.AiLlmProperties.Price price = new AiLlmConfig.AiLlmProperties.Price();
        price.setInputPerMillion(new BigDecimal("2.5"));
        price.setOutputPerMillion(new BigDecimal("10"));
        properties.getLlm().getPricing().put("openai", price);

        BigDecimal cost = recorder.estimateCost(
                new AiCompletionResult("回复", "openai", "deepseek-chat", 1_000_000, 500_000));

        assertThat(cost).isEqualByComparingTo("7.500000");
    }

    @Test
    void leavesCostUnknownWhenProviderDidNotReturnUsage() {
        properties.getLlm().getPricing().put("openai", price("1", "1"));

        assertThat(recorder.estimateCost(
                AiCompletionResult.withoutUsage("回复", "coze", null))).isNull();
    }

    @Test
    void leavesCostUnknownWhenProviderPriceMissing() {
        assertThat(recorder.estimateCost(
                new AiCompletionResult("回复", "openai", "gpt-4o-mini", 100, 50))).isNull();
    }

    @Test
    void treatsZeroPriceAsUnconfiguredInsteadOfFree() {
        properties.getLlm().getPricing().put("openai", price("0", "0"));

        assertThat(recorder.estimateCost(
                new AiCompletionResult("回复", "openai", "gpt-4o-mini", 100, 50))).isNull();
    }

    @Test
    void persistsServedUsageRow() {
        properties.getLlm().getPricing().put("openai", price("1", "1"));

        recorder.record(9, 11, new AiCompletionResult("回复", "openai", "deepseek-chat", 1000, 200));

        AiUsageRecord saved = captureSaved();
        assertThat(saved.getUserId()).isEqualTo(9);
        assertThat(saved.getConversationId()).isEqualTo(11);
        assertThat(saved.getProvider()).isEqualTo("openai");
        assertThat(saved.getModel()).isEqualTo("deepseek-chat");
        assertThat(saved.getInputTokens()).isEqualTo(1000);
        assertThat(saved.getOutputTokens()).isEqualTo(200);
        assertThat(saved.getServed()).isTrue();
        assertThat(saved.getEstimatedCost()).isNotNull();
    }

    @Test
    void marksFallbackAsUnservedWithoutUsageOrCost() {
        recorder.record(9, null,
                AiCompletionResult.withoutUsage("AI 服务暂时不可用，请稍后重试。", AiCompletionResult.PROVIDER_NONE, null));

        AiUsageRecord saved = captureSaved();
        assertThat(saved.getProvider()).isEqualTo(AiCompletionResult.PROVIDER_NONE);
        assertThat(saved.getServed()).isFalse();
        assertThat(saved.getInputTokens()).isNull();
        assertThat(saved.getOutputTokens()).isNull();
        assertThat(saved.getEstimatedCost()).isNull();
    }

    private AiUsageRecord captureSaved() {
        ArgumentCaptor<AiUsageRecord> captor = ArgumentCaptor.forClass(AiUsageRecord.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    private static AiLlmConfig.AiLlmProperties.Price price(String input, String output) {
        AiLlmConfig.AiLlmProperties.Price price = new AiLlmConfig.AiLlmProperties.Price();
        price.setInputPerMillion(new BigDecimal(input));
        price.setOutputPerMillion(new BigDecimal(output));
        return price;
    }
}
