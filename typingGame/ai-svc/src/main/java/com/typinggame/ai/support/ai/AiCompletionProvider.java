package com.typinggame.ai.support.ai;

/**
 * LLM 供应商适配接口：业务层只依赖此接口，切换供应商仅调整 `ai.llm.provider` 配置，
 * 不修改会话编排代码。实现必须自行完成协议转换，技术失败抛 {@link AiProviderException}
 * 由网关切换到备用供应商，最终降级文案由网关统一给出。
 */
public interface AiCompletionProvider {

    /** 配置中的供应商标识，如 coze / openai，匹配时忽略大小写。 */
    String name();

    /** 配置是否完整；false 时网关跳过该供应商，不发起网络调用。 */
    boolean available();

    /**
     * 生成回复；网络、鉴权、协议解析等技术失败抛 {@link AiProviderException}。
     *
     * @return 非空回复文本 + 实际 provider/model + 供应商 usage（未返回时 tokens 为 null），超长由实现截断
     */
    AiCompletionResult complete(String systemPrompt, String userMessage);
}
