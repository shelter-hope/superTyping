package com.typinggame.ai.support.ai;

import com.typinggame.ai.config.AiLlmConfig;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AiCompletionGatewayTest {

    @Test
    void usesPrimaryProviderWhenAvailable() {
        FakeProvider primary = new FakeProvider("coze", true, "主回复", false);
        FakeProvider fallback = new FakeProvider("openai", true, "备用回复", false);
        AiCompletionGateway gateway = new AiCompletionGateway(List.of(primary, fallback), props("coze", "openai"));

        assertThat(gateway.complete("系统", "问题").content()).isEqualTo("主回复");
        assertThat(primary.calls).isEqualTo(1);
        assertThat(fallback.calls).isZero();
    }

    @Test
    void switchesToFallbackWhenPrimaryFails() {
        FakeProvider primary = new FakeProvider("coze", true, null, true);
        FakeProvider fallback = new FakeProvider("openai", true, "备用回复", false);
        AiCompletionGateway gateway = new AiCompletionGateway(List.of(primary, fallback), props("coze", "openai"));

        assertThat(gateway.complete("系统", "问题").content()).isEqualTo("备用回复");
        assertThat(primary.calls).isEqualTo(1);
        assertThat(fallback.calls).isEqualTo(1);
    }

    @Test
    void skipsUnavailablePrimaryAndUsesFallback() {
        FakeProvider primary = new FakeProvider("coze", false, "不应被调用", false);
        FakeProvider fallback = new FakeProvider("openai", true, "备用回复", false);
        AiCompletionGateway gateway = new AiCompletionGateway(List.of(primary, fallback), props("coze", "openai"));

        assertThat(gateway.complete("系统", "问题").content()).isEqualTo("备用回复");
        assertThat(primary.calls).isZero();
        assertThat(fallback.calls).isEqualTo(1);
    }

    @Test
    void returnsFallbackReplyWhenAllProvidersFail() {
        FakeProvider primary = new FakeProvider("coze", true, null, true);
        FakeProvider fallback = new FakeProvider("openai", false, null, false);
        AiCompletionGateway gateway = new AiCompletionGateway(List.of(primary, fallback), props("coze", "openai"));

        AiCompletionResult result = gateway.complete("系统", "问题");

        assertThat(result.content()).isEqualTo(AiCompletionGateway.FALLBACK_REPLY);
        assertThat(result.served()).isFalse();
        assertThat(result.provider()).isEqualTo(AiCompletionResult.PROVIDER_NONE);
        assertThat(result.usageKnown()).isFalse();
    }

    @Test
    void ignoresBlankAndDuplicateProviderNames() {
        FakeProvider primary = new FakeProvider("coze", true, "主回复", false);
        AiLlmConfig.AiLlmProperties properties = props(" Coze ", "coze", " ", "openai");
        AiCompletionGateway gateway = new AiCompletionGateway(List.of(primary), properties);

        assertThat(gateway.complete("系统", "问题").content()).isEqualTo("主回复");
        assertThat(primary.calls).isEqualTo(1);
    }

    private static AiLlmConfig.AiLlmProperties props(String primary, String... fallbacks) {
        AiLlmConfig.AiLlmProperties properties = new AiLlmConfig.AiLlmProperties();
        properties.getLlm().setProvider(primary);
        properties.getLlm().setFallbackProviders(List.of(fallbacks));
        return properties;
    }

    private static final class FakeProvider implements AiCompletionProvider {
        private final String name;
        private final boolean available;
        private final String reply;
        private final boolean fail;
        private int calls;

        private FakeProvider(String name, boolean available, String reply, boolean fail) {
            this.name = name;
            this.available = available;
            this.reply = reply;
            this.fail = fail;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public boolean available() {
            return available;
        }

        @Override
        public AiCompletionResult complete(String systemPrompt, String userMessage) {
            calls++;
            if (fail) {
                throw new AiProviderException("模拟失败");
            }
            return AiCompletionResult.withoutUsage(reply, name, "test-model");
        }
    }
}
