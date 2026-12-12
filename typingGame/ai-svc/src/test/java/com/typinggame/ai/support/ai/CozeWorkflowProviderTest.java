package com.typinggame.ai.support.ai;

import com.typinggame.ai.support.client.LlmWorkflowClient;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Coze 供应商适配：只做协议桥接，token 用量必须保持未知而非伪造。
 */
class CozeWorkflowProviderTest {

    private final LlmWorkflowClient client = mock(LlmWorkflowClient.class);
    private final CozeWorkflowProvider provider = new CozeWorkflowProvider(client);

    @Test
    void nameAndAvailabilityFollowClient() {
        assertEquals(CozeWorkflowProvider.PROVIDER_NAME, provider.name());

        when(client.isConfigured()).thenReturn(false, true);
        assertFalse(provider.available());
        assertTrue(provider.available());
    }

    @Test
    void completeMarksUsageUnknown() {
        when(client.complete("sys", "hi")).thenReturn("回答");

        AiCompletionResult result = provider.complete("sys", "hi");

        assertEquals("回答", result.content());
        assertEquals("coze", result.provider());
        assertNull(result.inputTokens());
        assertNull(result.outputTokens());
        assertFalse(result.usageKnown());
        assertTrue(result.served());
    }
}
