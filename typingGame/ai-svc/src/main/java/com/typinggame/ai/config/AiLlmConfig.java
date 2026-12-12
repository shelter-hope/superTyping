package com.typinggame.ai.config;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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

    /** 外部内容审核客户端：超时独立配置，避免审核服务抖动把对话线程拖死。 */
    @Bean("moderationRestTemplate")
    public RestTemplate moderationRestTemplate(AiLlmProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeoutMs = properties.getModeration().getTimeoutMs();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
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
        private Quota quota = new Quota();
        private Safety safety = new Safety();
        private Moderation moderation = new Moderation();

        /**
         * 内容安全基线：输入超长/命中违禁词直接拒绝，输出命中违禁词替换为 mask。
         * 违禁词由环境变量注入（逗号分隔），默认空表示只做长度约束；
         * 关键词过滤是低成本兜底，合规场景应同时开启 moderation 叠加外部审核（见运营手册 §6.4）。
         */
        @Data
        public static class Safety {
            private boolean enabled = true;
            private int maxInputChars = 4000;
            private List<String> blockedWords = new ArrayList<>();
            private String mask = "***";
        }

        /**
         * 外部内容审核：POST JSON {text} 到 url，响应 {allowed, reason}。
         * 默认关闭；开启后本地关键词过滤通过才调用，失败默认按拒绝处理（fail-open 需显式打开）。
         */
        @Data
        public static class Moderation {
            private boolean enabled = false;
            private String url;
            private String apiKey;
            private boolean failOpen = false;
            private int timeoutMs = 1500;
        }

        /** 对话配额：<=0 表示不限制；按 Asia/Shanghai 自然日计数，Redis 故障时放行。 */
        @Data
        public static class Quota {
            private int dailyMessages = 50;
            private int dailyChars = 20000;
        }

        @Data
        public static class Llm {
            /** 首选供应商标识：coze / openai / none，匹配忽略大小写。 */
            private String provider = "coze";
            /** 首选失败后按顺序尝试的备用供应商。 */
            private List<String> fallbackProviders = new ArrayList<>();
            private String url;
            private String apiKey;
            private String workflowId;
            private int connectTimeoutMs = 3000;
            private int readTimeoutMs = 15000;
            private OpenAi openai = new OpenAi();
            /**
             * 按供应商配置 token 单价（元 / 百万 token），用于预估调用成本。
             * 未配置的供应商不计算费用（记录为未知），避免用默认 0 伪装成「免费」。
             */
            private Map<String, Price> pricing = new LinkedHashMap<>();
        }

        /** 供应商单价；input/output 均按百万 token 计价。 */
        @Data
        public static class Price {
            private BigDecimal inputPerMillion = BigDecimal.ZERO;
            private BigDecimal outputPerMillion = BigDecimal.ZERO;
        }

        /** OpenAI 兼容端点配置，可指向 DeepSeek、通义等兼容服务。 */
        @Data
        public static class OpenAi {
            private String baseUrl;
            private String apiKey;
            private String model = "gpt-4o-mini";
        }
    }
}
