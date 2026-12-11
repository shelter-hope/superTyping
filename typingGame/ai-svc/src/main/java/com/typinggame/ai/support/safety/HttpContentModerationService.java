package com.typinggame.ai.support.safety;

import com.typinggame.ai.config.AiLlmConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * HTTP 外部内容审核客户端：POST `{text}`，响应 `{allowed, reason}`。
 *
 * <p>仅在 `ai.moderation.enabled=true` 时装配；调用失败按 `fail-open` 决定放行或拒绝，
 * 默认 fail-fast（拒绝），符合「审核失败按拒绝处理」的合规要求。日志不输出原文与密钥。</p>
 *
 * <p>线程安全：RestTemplate 与配置构造后只读，可并发调用。</p>
 */
@Service
@ConditionalOnProperty(name = "ai.moderation.enabled", havingValue = "true")
public class HttpContentModerationService implements ContentModerationService {

    private static final Logger log = LoggerFactory.getLogger(HttpContentModerationService.class);
    private static final String DEFAULT_REJECT_REASON = "输入包含不当内容，请调整后再试。";
    private static final String UNAVAILABLE_REJECT_REASON = "内容审核服务暂不可用，请稍后再试。";

    private final RestTemplate restTemplate;
    private final AiLlmConfig.AiLlmProperties.Moderation config;

    public HttpContentModerationService(@Qualifier("moderationRestTemplate") RestTemplate restTemplate,
                                        AiLlmConfig.AiLlmProperties properties) {
        this.restTemplate = restTemplate;
        this.config = properties.getModeration();
        if (config.getUrl() == null || config.getUrl().isBlank()) {
            throw new IllegalStateException("已开启外部内容审核，但 ai.moderation.url 未配置");
        }
    }

    @Override
    public String rejectionReason(String text) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (config.getApiKey() != null && !config.getApiKey().isBlank()) {
            headers.setBearerAuth(config.getApiKey());
        }
        try {
            ModerationResponse response = restTemplate.postForObject(config.getUrl(),
                    new HttpEntity<>(Map.of("text", text), headers), ModerationResponse.class);
            if (response == null) {
                return onFailure("空响应");
            }
            if (Boolean.TRUE.equals(response.allowed())) {
                return null;
            }
            log.warn("外部内容审核拒绝输入: length={}", text.length());
            return response.reason() == null || response.reason().isBlank()
                    ? DEFAULT_REJECT_REASON : response.reason();
        } catch (RestClientException exception) {
            return onFailure(exception.getClass().getSimpleName());
        }
    }

    private String onFailure(String detail) {
        log.warn("外部内容审核调用失败({})，按{}处理", detail, config.isFailOpen() ? "放行" : "拒绝");
        return config.isFailOpen() ? null : UNAVAILABLE_REJECT_REASON;
    }

    /** 审核服务响应体。 */
    public record ModerationResponse(Boolean allowed, String reason) {
    }
}
