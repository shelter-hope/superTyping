package com.typinggame.ai.support.safety;

import com.typinggame.ai.config.AiLlmConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** 外部内容审核：通过/拒绝/自定义原因/服务异常时的 fail-fast 与 fail-open。 */
class HttpContentModerationServiceTest {

    private static final String URL = "http://moderation.local/check";

    private RestTemplate restTemplate;
    private MockRestServiceServer server;
    private AiLlmConfig.AiLlmProperties properties;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        properties = new AiLlmConfig.AiLlmProperties();
        properties.getModeration().setEnabled(true);
        properties.getModeration().setUrl(URL);
        properties.getModeration().setApiKey("secret");
    }

    @Test
    void allowsWhenModerationApproves() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer secret"))
                .andExpect(jsonPath("$.text").value("正常内容"))
                .andRespond(withSuccess("{\"allowed\":true}", MediaType.APPLICATION_JSON));

        assertNull(service().rejectionReason("正常内容"));
        server.verify();
    }

    @Test
    void returnsProviderReasonWhenBlocked() {
        server.expect(requestTo(URL))
                .andRespond(withSuccess("{\"allowed\":false,\"reason\":\"涉及违规内容\"}", MediaType.APPLICATION_JSON));

        assertEquals("涉及违规内容", service().rejectionReason("某内容"));
    }

    @Test
    void fallsBackToDefaultReasonWhenProviderOmitsIt() {
        server.expect(requestTo(URL))
                .andRespond(withSuccess("{\"allowed\":false}", MediaType.APPLICATION_JSON));

        assertEquals("输入包含不当内容，请调整后再试。", service().rejectionReason("某内容"));
    }

    @Test
    void rejectsWhenProviderFailsAndFailOpenDisabled() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertEquals("内容审核服务暂不可用，请稍后再试。", service().rejectionReason("某内容"));
    }

    @Test
    void allowsWhenProviderFailsAndFailOpenEnabled() {
        properties.getModeration().setFailOpen(true);
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertNull(service().rejectionReason("某内容"));
    }

    @Test
    void failsFastOnMissingUrl() {
        properties.getModeration().setUrl(" ");

        assertThrows(IllegalStateException.class, this::service);
    }

    private HttpContentModerationService service() {
        return new HttpContentModerationService(restTemplate, properties);
    }
}
