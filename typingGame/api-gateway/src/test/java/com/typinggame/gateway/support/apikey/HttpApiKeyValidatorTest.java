package com.typinggame.gateway.support.apikey;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 开放 API Key 远程校验：信封解析与失败语义必须与 auth-svc 契约一致，
 * 任何网络/状态异常都要上抛，由过滤器统一转 503（fail-closed）。
 */
class HttpApiKeyValidatorTest {

    private static HttpApiKeyValidator validator(
            org.springframework.web.reactive.function.client.ExchangeFunction exchange, long timeoutMs) {
        WebClient.Builder builder = WebClient.builder().exchangeFunction(exchange);
        return new HttpApiKeyValidator(builder, "http://auth-svc",
                "/auth-svc/api/v1/internal/api-keys/validate", timeoutMs);
    }

    private static ClientResponse okJson(String body) {
        return ClientResponse.create(HttpStatus.OK)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .body(body)
                .build();
    }

    @Test
    void validKeyReturnsScopesAndQuotaFlag() {
        ApiKeyValidation validation = validator(request -> Mono.just(okJson(
                "{\"code\":200,\"data\":{\"valid\":true,\"keyId\":1,\"userId\":7,"
                        + "\"scopes\":[\"leaderboard:read\"],\"quotaExceeded\":true}}")), 500)
                .validate("kd_x").block();

        assertTrue(validation.available());
        assertTrue(validation.valid());
        assertEquals(Set.of("leaderboard:read"), validation.scopes());
        assertTrue(validation.quotaExceeded());
    }

    @Test
    void missingDataIsTreatedAsInvalid() {
        ApiKeyValidation validation = validator(request -> Mono.just(okJson("{\"code\":200,\"data\":null}")), 500)
                .validate("kd_x").block();

        assertTrue(validation.available());
        assertFalse(validation.valid());
        assertTrue(validation.scopes().isEmpty());
        assertFalse(validation.quotaExceeded());
    }

    @Test
    void invalidFlagIsRespected() {
        ApiKeyValidation validation = validator(request -> Mono.just(okJson(
                "{\"data\":{\"valid\":false}}")), 500).validate("kd_x").block();

        assertFalse(validation.valid());
    }

    @Test
    void nullScopesDegradeToEmptySet() {
        ApiKeyValidation validation = validator(request -> Mono.just(okJson(
                "{\"data\":{\"valid\":true,\"scopes\":null,\"quotaExceeded\":false}}")), 500)
                .validate("kd_x").block();

        assertTrue(validation.valid());
        assertTrue(validation.scopes().isEmpty());
        assertFalse(validation.quotaExceeded());
    }

    @Test
    void serverErrorPropagatesForFailClosedHandling() {
        assertThrows(RuntimeException.class, () -> validator(request -> Mono.just(
                ClientResponse.create(HttpStatus.INTERNAL_SERVER_ERROR).body("boom").build()), 500)
                .validate("kd_x").block());
    }

    @Test
    void slowAuthServiceTimesOut() {
        assertThrows(RuntimeException.class, () -> validator(
                request -> Mono.delay(Duration.ofMillis(80)).thenReturn(okJson("{\"data\":{\"valid\":true}}")),
                5).validate("kd_x").block());
    }
}
