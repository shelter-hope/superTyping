package com.typinggame.ai.support.ai;

/**
 * 单次 LLM 调用结果：业务只消费 {@code content}，用量与成本核算依赖 provider/model/tokens。
 *
 * <p>约束：供应商未返回 usage 时 tokens 必须保持 null，由上层标注「用量未知」；
 * 禁止用字符数估算 token，否则成本报表会变成伪数据。
 */
public record AiCompletionResult(
        String content,
        String provider,
        String model,
        Integer inputTokens,
        Integer outputTokens) {

    /** 所有供应商均不可用时由网关写入的占位标识，聚合时计入「降级」而不是任何供应商成本。 */
    public static final String PROVIDER_NONE = "none";

    public static AiCompletionResult withoutUsage(String content, String provider, String model) {
        return new AiCompletionResult(content, provider, model, null, null);
    }

    /** 只有输入与输出 token 都拿到才视为用量已知，缺一项即未知。 */
    public boolean usageKnown() {
        return inputTokens != null && outputTokens != null;
    }

    /** 是否有真实供应商承接；false 表示网关降级兜底。 */
    public boolean served() {
        return provider != null && !PROVIDER_NONE.equalsIgnoreCase(provider);
    }
}
