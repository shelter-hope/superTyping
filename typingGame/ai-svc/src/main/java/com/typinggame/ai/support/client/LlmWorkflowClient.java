package com.typinggame.ai.support.client;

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

import java.util.HashMap;
import java.util.Map;

/**
 * 第三方 LLM / Coze workflow HTTP 封装；失败返回可读中文降级文案，不抛到业务层。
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

    public String complete(String systemPrompt, String userMessage) {
        String url = properties.getLlm().getUrl();
        if (url == null || url.isBlank()) {
            return "LLM 未配置。请在服务端配置 ai.llm.url（例如 Coze workflow/run 地址）后使用。";
        }
        String workflowId = properties.getLlm().getWorkflowId();
        if (workflowId == null || workflowId.isBlank()) {
            return "未配置 workflowId。请在 ai.llm.workflow-id 中配置你的第三方工作流 ID。";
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
            body.put("workflow_id", workflowId);
            body.put("parameters", params);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            String apiKey = properties.getLlm().getApiKey();
            if (apiKey != null && !apiKey.isBlank()) {
                headers.set("Authorization", "Bearer " + apiKey);
            }

            ResponseEntity<String> response = restTemplate.exchange(
                    url, HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                return parseReply(response.getBody());
            }
            return "LLM 调用失败，HTTP 状态码：" + response.getStatusCode().value();
        } catch (ResourceAccessException e) {
            log.warn("LLM 调用超时或网络不可达: {}", e.getMessage());
            return "LLM 服务暂时不可用，请稍后重试。";
        } catch (Exception e) {
            log.warn("LLM 调用失败: {}", e.getMessage());
            return "LLM 服务调用失败，请稍后重试。";
        }
    }

    private String parseReply(String respBody) {
        try {
            JsonNode root = objectMapper.readTree(respBody);
            JsonNode dataNode = root.path("data");
            if (dataNode.isTextual()) {
                return dataNode.asText();
            }
            if (dataNode.isObject()) {
                if (dataNode.has("output")) {
                    return dataNode.path("output").asText();
                }
                if (dataNode.has("answer")) {
                    return dataNode.path("answer").asText();
                }
            }
            if (root.has("output")) {
                return root.path("output").asText();
            }
            if (root.has("result")) {
                return root.path("result").asText();
            }
            return limitReply(respBody);
        } catch (Exception parseEx) {
            log.warn("解析 LLM 响应失败: {}", parseEx.getMessage());
            return limitReply(respBody);
        }
    }

    private String limitReply(String reply) {
        if (reply == null || reply.isBlank()) {
            return "LLM 未返回有效内容，请稍后重试。";
        }
        return reply.length() > MAX_REPLY_LENGTH ? reply.substring(0, MAX_REPLY_LENGTH) : reply;
    }
}
