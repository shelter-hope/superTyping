package com.typinggame.ai.support.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.ai.config.AiLlmConfig.AiLlmProperties;
import com.typinggame.ai.support.ai.AiProviderException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Coze 工作流传输层：协议解析分支多且直接决定 AI 回复是否可用，锁定各响应形态与失败降级。
 */
class LlmWorkflowClientTest {

    private final RestTemplate restTemplate = mock(RestTemplate.class);
    private final AiLlmProperties properties = new AiLlmProperties();
    private final LlmWorkflowClient client =
            new LlmWorkflowClient(restTemplate, properties, new ObjectMapper());

    private void configure(String url, String workflowId, String apiKey) {
        properties.getLlm().setUrl(url);
        properties.getLlm().setWorkflowId(workflowId);
        properties.getLlm().setApiKey(apiKey);
    }

    private ResponseEntity<String> respondWith(String body) {
        return ResponseEntity.ok(body);
    }

    private void stubExchange(ResponseEntity<String> response) {
        when(restTemplate.exchange(eq("https://coze/workflow"), eq(HttpMethod.POST),
                any(HttpEntity.class), eq(String.class))).thenReturn(response);
    }

    @Test
    void isConfiguredRequiresBothUrlAndWorkflowId() {
        configure(null, null, null);
        assertFalse(client.isConfigured());
        configure("  ", "wf", null);
        assertFalse(client.isConfigured());
        configure("https://coze/workflow", " ", null);
        assertFalse(client.isConfigured());
        configure("https://coze/workflow", "wf", null);
        assertTrue(client.isConfigured());
    }

    @Test
    void completeRejectsMissingConfiguration() {
        configure(null, null, null);

        AiProviderException error = assertThrows(AiProviderException.class, () -> client.complete("sys", "hi"));

        assertEquals("Coze 工作流未配置 url 或 workflowId", error.getMessage());
    }

    @Test
    void completeSendsPromptAndBearerToken() {
        configure("https://coze/workflow", "wf", "secret");
        stubExchange(respondWith("{\"data\":\"你好\"}"));

        assertEquals("你好", client.complete("你是教练", "怎么练"));

        ArgumentCaptor<HttpEntity> entity = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).exchange(eq("https://coze/workflow"), eq(HttpMethod.POST),
                entity.capture(), eq(String.class));
        assertEquals("Bearer secret", entity.getValue().getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        String body = String.valueOf(entity.getValue().getBody());
        assertTrue(body.contains("你是教练"));
        assertTrue(body.contains("用户提问：怎么练"));
    }

    @Test
    void completeOmitsAuthorizationWhenApiKeyBlank() {
        configure("https://coze/workflow", "wf", " ");
        stubExchange(respondWith("{\"output\":\"ok\"}"));

        assertEquals("ok", client.complete("  ", "hi"));

        ArgumentCaptor<HttpEntity> entity = ArgumentCaptor.forClass(HttpEntity.class);
        verify(restTemplate).exchange(eq("https://coze/workflow"), eq(HttpMethod.POST),
                entity.capture(), eq(String.class));
        assertFalse(entity.getValue().getHeaders().containsKey(HttpHeaders.AUTHORIZATION));
    }

    @Test
    void parsesAllSupportedReplyShapes() {
        configure("https://coze/workflow", "wf", null);

        stubExchange(respondWith("{\"data\":{\"output\":\"数据输出\"}}"));
        assertEquals("数据输出", client.complete(null, "q"));

        stubExchange(respondWith("{\"data\":{\"answer\":\"数据回答\"}}"));
        assertEquals("数据回答", client.complete(null, "q"));

        stubExchange(respondWith("{\"output\":\"顶层输出\"}"));
        assertEquals("顶层输出", client.complete(null, "q"));

        stubExchange(respondWith("{\"result\":\"顶层结果\"}"));
        assertEquals("顶层结果", client.complete(null, "q"));

        stubExchange(respondWith("纯文本回复"));
        assertEquals("纯文本回复", client.complete(null, "q"));
    }

    @Test
    void truncatesOverlongReply() {
        configure("https://coze/workflow", "wf", null);
        stubExchange(respondWith("x".repeat(12001)));

        assertEquals(12000, client.complete(null, "q").length());
    }

    @Test
    void blankDataFallsBackToRawBody() {
        configure("https://coze/workflow", "wf", null);
        stubExchange(respondWith("{\"data\":\"  \"}"));

        // 解析到空白内容时按互联网兜底策略回退原文，而不是中断对话
        assertEquals("{\"data\":\"  \"}", client.complete(null, "q"));
    }

    @Test
    void non2xxAndEmptyBodyAreProviderFailures() {
        configure("https://coze/workflow", "wf", null);
        stubExchange(ResponseEntity.status(500).body("error"));

        AiProviderException statusError =
                assertThrows(AiProviderException.class, () -> client.complete(null, "q"));
        assertTrue(statusError.getMessage().contains("500"));

        stubExchange(ResponseEntity.ok().build());
        AiProviderException emptyError =
                assertThrows(AiProviderException.class, () -> client.complete(null, "q"));
        assertTrue(emptyError.getMessage().contains("200"));
    }

    @Test
    void networkAndUnknownFailuresAreWrapped() {
        configure("https://coze/workflow", "wf", null);
        when(restTemplate.exchange(eq("https://coze/workflow"), eq(HttpMethod.POST),
                any(HttpEntity.class), eq(String.class)))
                .thenThrow(new ResourceAccessException("timeout"));

        AiProviderException timeout =
                assertThrows(AiProviderException.class, () -> client.complete(null, "q"));
        assertEquals("Coze 工作流超时或网络不可达", timeout.getMessage());

        when(restTemplate.exchange(eq("https://coze/workflow"), eq(HttpMethod.POST),
                any(HttpEntity.class), eq(String.class)))
                .thenThrow(new IllegalStateException("boom"));

        AiProviderException wrapped =
                assertThrows(AiProviderException.class, () -> client.complete(null, "q"));
        assertEquals("Coze 工作流调用失败", wrapped.getMessage());
    }
}
