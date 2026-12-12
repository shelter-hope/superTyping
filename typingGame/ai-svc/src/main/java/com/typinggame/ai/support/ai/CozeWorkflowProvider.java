package com.typinggame.ai.support.ai;

import com.typinggame.ai.support.client.LlmWorkflowClient;
import org.springframework.stereotype.Component;

/**
 * Coze 工作流供应商适配：把通用供应商接口接到既有的 {@link LlmWorkflowClient}，
 * 不改变原有工作流协议与超时配置。
 */
@Component
public class CozeWorkflowProvider implements AiCompletionProvider {

    public static final String PROVIDER_NAME = "coze";

    private final LlmWorkflowClient llmWorkflowClient;

    public CozeWorkflowProvider(LlmWorkflowClient llmWorkflowClient) {
        this.llmWorkflowClient = llmWorkflowClient;
    }

    @Override
    public String name() {
        return PROVIDER_NAME;
    }

    @Override
    public boolean available() {
        return llmWorkflowClient.isConfigured();
    }

    @Override
    public AiCompletionResult complete(String systemPrompt, String userMessage) {
        // Coze 工作流响应不暴露 token usage，保持 tokens 为空由后台按「用量未知」统计
        return AiCompletionResult.withoutUsage(
                llmWorkflowClient.complete(systemPrompt, userMessage), PROVIDER_NAME, null);
    }
}
