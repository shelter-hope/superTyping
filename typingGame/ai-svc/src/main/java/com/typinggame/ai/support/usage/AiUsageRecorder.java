package com.typinggame.ai.support.usage;

import com.typinggame.ai.config.AiLlmConfig.AiLlmProperties;
import com.typinggame.ai.entity.AiUsageRecord;
import com.typinggame.ai.repository.AiUsageRecordRepository;
import com.typinggame.ai.support.ai.AiCompletionResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * AI 用量与成本埋点：把每次调用的 provider/model/tokens 落库，并按供应商配置单价估算费用。
 *
 * <p>口径：供应商未返回 usage（tokens 为空）或未配置该供应商单价时，费用保持 null，
 * 由聚合接口标注「用量未知 / 未定价」，不写入 0 以免被误读为免费。
 *
 * <p>事务：独立事务写入；失败向上抛出，由会话编排捕获并降级，不得阻断已生成的回复。
 */
@Slf4j
@Component
public class AiUsageRecorder {

    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);
    private static final int COST_SCALE = 6;

    private final AiUsageRecordRepository repository;
    private final AiLlmProperties properties;

    public AiUsageRecorder(AiUsageRecordRepository repository, AiLlmProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(Integer userId, Integer conversationId, AiCompletionResult result) {
        if (result == null) {
            return;
        }
        AiUsageRecord record = new AiUsageRecord();
        record.setUserId(userId);
        record.setConversationId(conversationId);
        record.setProvider(result.served() ? result.provider() : AiCompletionResult.PROVIDER_NONE);
        record.setModel(result.model());
        record.setInputTokens(result.inputTokens());
        record.setOutputTokens(result.outputTokens());
        record.setEstimatedCost(estimateCost(result));
        record.setServed(result.served());
        repository.save(record);
    }

    /** 预估费用（元）；用量未知，或该供应商单价未配置/为 0（视为未定价）时返回 null。 */
    BigDecimal estimateCost(AiCompletionResult result) {
        if (!result.usageKnown()) {
            return null;
        }
        AiLlmProperties.Price price = resolvePrice(result.provider());
        if (!priced(price)) {
            return null;
        }
        BigDecimal input = partCost(result.inputTokens(), price.getInputPerMillion());
        BigDecimal output = partCost(result.outputTokens(), price.getOutputPerMillion());
        return input.add(output).setScale(COST_SCALE, RoundingMode.HALF_UP);
    }

    /** 输入/输出单价都必须大于 0 才视为已定价；0 或空表示运维尚未配置，不能当免费。 */
    private static boolean priced(AiLlmProperties.Price price) {
        return price != null
                && price.getInputPerMillion() != null && price.getInputPerMillion().signum() > 0
                && price.getOutputPerMillion() != null && price.getOutputPerMillion().signum() > 0;
    }

    private AiLlmProperties.Price resolvePrice(String provider) {
        if (provider == null || properties.getLlm().getPricing() == null) {
            return null;
        }
        AiLlmProperties.Price price = properties.getLlm().getPricing().get(provider);
        if (price == null) {
            price = properties.getLlm().getPricing().get(provider.toLowerCase(Locale.ROOT));
        }
        return price;
    }

    private static BigDecimal partCost(int tokens, BigDecimal perMillion) {
        if (tokens <= 0) {
            return BigDecimal.ZERO;
        }
        return perMillion.multiply(BigDecimal.valueOf(tokens))
                .divide(MILLION, COST_SCALE, RoundingMode.HALF_UP);
    }
}
