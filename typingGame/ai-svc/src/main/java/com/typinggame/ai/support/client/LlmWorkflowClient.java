package com.typinggame.ai.support.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.ai.config.AiLlmConfig;
import com.typinggame.ai.support.ai.AiProviderException;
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

import java.util.HashMap;
import java.util.Map;

/**
 * Coze 工作流协议传输封装：只负责 HTTP 调用与响应解析，技术失败抛 {@link AiProviderException}
 * 交由上层供应商网关决定是否切换备用供应商。
 */
@Slf4j
@Component
public class LlmWorkflowClient {
    private static final int MAX_REPLY_LENGTH = 12000;

    private final RestTemplate restTemplate;
    private final AiLlmConfig.AiLlmProperties properties;
    private final ObjectMapper objectMapper;

    public LlmWorkflowClient(@Qualifier("aiRestTemplate") RestTemplate restTemplate,
                             AiLlmConfig.AiLlmProperties properties,
                             ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /** url 与 workflowId 均配置才算可用，避免空配置时发起无效请求。 */
    public boolean isConfigured() {
        String url = properties.getLlm().getUrl();
        String workflowId = properties.getLlm().getWorkflowId();
        return url != null && !url.isBlank() && workflowId != null && !workflowId.isBlank();
    }

    public String complete(String systemPrompt, String userMessage) {
        if (!isConfigured()) {
            throw new AiProviderException("Coze 工作流未配置 url 或 workflowId");
        }
        try {
            StringBuilder inputBuilder = new StringBuilder();
            if (systemPrompt != null && !systemPrompt.isBlank()) {
                inputBuilder.append(systemPrompt).append("\n\n");
            }
            inputBuilder.append("用户提问：").append(userMessage);

            Map<String, Object> params = new HashMap<>();
            params.put("input", inputBuilder.toString());
            Map<String, Object> body = new HashMap<>();
            body.put("workflow_id", properties.getLlm().getWorkflowId());
            body.put("parameters", params);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            String apiKey = properties.getLlm().getApiKey();
            if (apiKey != null && !apiKey.isBlank()) {
                headers.set("Authorization", "Bearer " + apiKey);
            }

            ResponseEntity<String> response = restTemplate.exchange(
                    properties.getLlm().getUrl(), HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                throw new AiProviderException("Coze 工作流返回异常状态：" + response.getStatusCode().value());
            }
            return parseReply(response.getBody());
        } catch (ResourceAccessException e) {
            log.warn("LLM 调用超时或网络不可达: {}", e.getMessage());
            throw new AiProviderException("Coze 工作流超时或网络不可达", e);
        } catch (AiProviderException e) {
            throw e;
        } catch (Exception e) {
            log.warn("LLM 调用失败: {}", e.getMessage());
            throw new AiProviderException("Coze 工作流调用失败", e);
        }
    }

    private String parseReply(String respBody) {
        try {
            JsonNode root = objectMapper.readTree(respBody);
            JsonNode dataNode = root.path("data");
            if (dataNode.isTextual()) {
                return limitReply(dataNode.asText());
            }
            if (dataNode.isObject()) {
                if (dataNode.has("output")) {
                    return limitReply(dataNode.path("output").asText());
                }
                if (dataNode.has("answer")) {
                    return limitReply(dataNode.path("answer").asText());
                }
            }
            if (root.has("output")) {
                return limitReply(root.path("output").asText());
            }
            if (root.has("result")) {
                return limitReply(root.path("result").asText());
            }
            return limitReply(respBody);
        } catch (Exception parseEx) {
            log.warn("解析 LLM 响应失败: {}", parseEx.getMessage());
            return limitReply(respBody);
        }
    }

    private String limitReply(String reply) {
        if (reply == null || reply.isBlank()) {
            throw new AiProviderException("Coze 工作流未返回有效内容");
        }
        return reply.length() > MAX_REPLY_LENGTH ? reply.substring(0, MAX_REPLY_LENGTH) : reply;
    }
}
