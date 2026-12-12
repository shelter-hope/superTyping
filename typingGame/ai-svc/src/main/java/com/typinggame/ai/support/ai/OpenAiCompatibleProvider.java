package com.typinggame.ai.support.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.ai.config.AiLlmConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容协议供应商（chat/completions）：通过 `ai.llm.openai.*` 配置即可切换，
 * 适配 OpenAI、DeepSeek、通义等兼容端点；技术失败抛 {@link AiProviderException} 由网关降级。
 */
@Slf4j
@Component
public class OpenAiCompatibleProvider implements AiCompletionProvider {

    public static final String PROVIDER_NAME = "openai";
    private static final int MAX_REPLY_LENGTH = 12000;

    private final RestTemplate restTemplate;
    private final AiLlmConfig.AiLlmProperties properties;
    private final ObjectMapper objectMapper;

    public OpenAiCompatibleProvider(@Qualifier("aiRestTemplate") RestTemplate restTemplate,
                                    AiLlmConfig.AiLlmProperties properties,
                                    ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    public String name() {
        return PROVIDER_NAME;
    }

    @Override
    public boolean available() {
        AiLlmConfig.AiLlmProperties.OpenAi openAi = properties.getLlm().getOpenai();
        return openAi != null
                && openAi.getBaseUrl() != null && !openAi.getBaseUrl().isBlank()
                && openAi.getModel() != null && !openAi.getModel().isBlank();
    }

    @Override
    public AiCompletionResult complete(String systemPrompt, String userMessage) {
        AiLlmConfig.AiLlmProperties.OpenAi openAi = properties.getLlm().getOpenai();
        if (!available()) {
            throw new AiProviderException("OpenAI 兼容端点未配置 base-url 或 model");
        }
        try {
            List<Map<String, String>> messages = new ArrayList<>();
            if (systemPrompt != null && !systemPrompt.isBlank()) {
                messages.add(Map.of("role", "system", "content", systemPrompt));
            }
            messages.add(Map.of("role", "user", "content", userMessage));

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", openAi.getModel());
            body.put("messages", messages);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            if (openAi.getApiKey() != null && !openAi.getApiKey().isBlank()) {
                headers.set("Authorization", "Bearer " + openAi.getApiKey());
            }

            String url = trimTrailingSlash(openAi.getBaseUrl()) + "/chat/completions";
            ResponseEntity<String> response = restTemplate.exchange(
                    url, HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new AiProviderException("OpenAI 兼容端点返回异常状态：" + response.getStatusCode().value());
            }
            return parseResult(response.getBody(), openAi.getModel());
        } catch (ResourceAccessException e) {
            log.warn("OpenAI 兼容端点超时或网络不可达: {}", e.getMessage());
            throw new AiProviderException("OpenAI 兼容端点超时或网络不可达", e);
        } catch (AiProviderException e) {
            throw e;
        } catch (Exception e) {
            log.warn("OpenAI 兼容端点调用失败: {}", e.getMessage());
            throw new AiProviderException("OpenAI 兼容端点调用失败", e);
        }
    }

    private AiCompletionResult parseResult(String respBody, String model) throws Exception {
        JsonNode root = objectMapper.readTree(respBody);
        JsonNode choices = root.path("choices");
        if (choices.isArray() && !choices.isEmpty()) {
            String content = choices.get(0).path("message").path("content").asText(null);
            if (content != null && !content.isBlank()) {
                JsonNode usage = root.path("usage");
                return new AiCompletionResult(
                        limitReply(content), PROVIDER_NAME, model,
                        tokenCount(usage, "prompt_tokens"), tokenCount(usage, "completion_tokens"));
            }
        }
        throw new AiProviderException("OpenAI 兼容端点未返回有效内容");
    }

    /** 兼容端点未返回 usage 时保持 null（未知），不能用估算值替代。 */
    private static Integer tokenCount(JsonNode usage, String field) {
        if (usage == null || !usage.hasNonNull(field)) {
            return null;
        }
        int value = usage.get(field).asInt(-1);
        return value < 0 ? null : value;
    }

    private String limitReply(String reply) {
        return reply.length() > MAX_REPLY_LENGTH ? reply.substring(0, MAX_REPLY_LENGTH) : reply;
    }

    private String trimTrailingSlash(String url) {
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
