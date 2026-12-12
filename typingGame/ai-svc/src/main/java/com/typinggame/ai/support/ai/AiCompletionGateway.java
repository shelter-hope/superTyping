package com.typinggame.ai.support.ai;

import com.typinggame.ai.config.AiLlmConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 供应商网关：按 `ai.llm.provider` 首选、`ai.llm.fallback-providers` 备用的顺序调用；
 * 任一供应商技术失败即切换下一个，全部不可用时返回统一中文降级文案。
 * 业务层只依赖本类，切换供应商无需改代码。
 */
@Slf4j
@Component
public class AiCompletionGateway {

    /** 所有供应商均不可用时的兜底回复，保证会话链路不中断。 */
    static final String FALLBACK_REPLY = "AI 服务暂时不可用，请稍后重试。";

    private final Map<String, AiCompletionProvider> providers = new LinkedHashMap<>();
    private final AiLlmConfig.AiLlmProperties properties;

    public AiCompletionGateway(List<AiCompletionProvider> providerList,
                               AiLlmConfig.AiLlmProperties properties) {
        this.properties = properties;
        for (AiCompletionProvider provider : providerList) {
            providers.put(provider.name().toLowerCase(Locale.ROOT), provider);
        }
    }

    public AiCompletionResult complete(String systemPrompt, String userMessage) {
        for (String name : resolveOrder()) {
            AiCompletionProvider provider = providers.get(name);
            if (provider == null || !provider.available()) {
                continue;
            }
            try {
                return provider.complete(systemPrompt, userMessage);
            } catch (AiProviderException e) {
                log.warn("AI 供应商 {} 调用失败，尝试下一个: {}", name, e.getMessage());
            }
        }
        log.warn("AI 供应商均不可用，返回降级文案，configured={}", resolveOrder());
        return AiCompletionResult.withoutUsage(FALLBACK_REPLY, AiCompletionResult.PROVIDER_NONE, null);
    }

    /** 首选供应商在前，备用供应商按配置顺序去重；忽略空值。 */
    private List<String> resolveOrder() {
        List<String> ordered = new ArrayList<>();
        addIfPresent(ordered, properties.getLlm().getProvider());
        List<String> fallbacks = properties.getLlm().getFallbackProviders();
        if (fallbacks != null) {
            fallbacks.forEach(name -> addIfPresent(ordered, name));
        }
        return ordered;
    }

    private void addIfPresent(List<String> ordered, String name) {
        if (name == null || name.isBlank()) {
            return;
        }
        String normalized = name.trim().toLowerCase(Locale.ROOT);
        if (!ordered.contains(normalized)) {
            ordered.add(normalized);
        }
    }
}
