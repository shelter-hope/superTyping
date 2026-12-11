package com.typinggame.ai.support.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.ai.config.AiLlmConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OpenAiCompatibleProviderTest {

    private RestTemplate restTemplate;
    private AiLlmConfig.AiLlmProperties properties;
    private OpenAiCompatibleProvider provider;

    @BeforeEach
    void setUp() {
        restTemplate = mock(RestTemplate.class);
        properties = new AiLlmConfig.AiLlmProperties();
        provider = new OpenAiCompatibleProvider(restTemplate, properties, new ObjectMapper());
    }

    @Test
    void unavailableWhenBaseUrlOrModelMissing() {
        assertThat(provider.available()).isFalse();

        properties.getLlm().getOpenai().setBaseUrl("https://example.com/v1");
        assertThat(provider.available()).isTrue();

        properties.getLlm().getOpenai().setModel(" ");
        assertThat(provider.available()).isFalse();
    }

    @Test
    void returnsMessageContentFromCompatibleResponse() {
        configureOpenAi("https://example.com/v1/", "deepseek-chat");
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>(
                        "{\"choices\":[{\"message\":{\"content\":\"你好\"}}]}", HttpStatus.OK));

        assertThat(provider.complete("系统提示", "用户问题")).isEqualTo("你好");
    }

    @Test
    void throwsProviderExceptionOnNonSuccessStatus() {
        configureOpenAi("https://example.com/v1", "deepseek-chat");
        when(restTemplate.exchange(anyString(), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(new ResponseEntity<>("{}", HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> provider.complete("系统提示", "用户问题"))
                .isInstanceOf(AiProviderException.class);
    }

    private void configureOpenAi(String baseUrl, String model) {
        properties.getLlm().getOpenai().setBaseUrl(baseUrl);
        properties.getLlm().getOpenai().setModel(model);
        properties.getLlm().getOpenai().setApiKey("test-key");
    }
}
