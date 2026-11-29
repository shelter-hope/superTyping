package com.typinggame.ai.config;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

/** AI LLM / 工作流 HTTP 客户端配置（与集群内 RestTemplate 分离）。 */
@Slf4j
@Configuration
public class AiLlmConfig {

    @Bean("aiRestTemplate")
    public RestTemplate aiRestTemplate(AiLlmProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.getLlm().getConnectTimeoutMs());
        factory.setReadTimeout(properties.getLlm().getReadTimeoutMs());
        return new RestTemplate(factory);
    }

    @Bean
    @ConfigurationProperties(prefix = "ai")
    public AiLlmProperties aiLlmProperties() {
        return new AiLlmProperties();
    }

    @Data
    public static class AiLlmProperties {
        private Llm llm = new Llm();
        private int defaultRobotId = 1;
        private String defaultConversationTitle = "默认";

        @Data
        public static class Llm {
            private String url;
            private String apiKey;
            private String workflowId;
            private int connectTimeoutMs = 3000;
            private int readTimeoutMs = 15000;
        }
    }
}
