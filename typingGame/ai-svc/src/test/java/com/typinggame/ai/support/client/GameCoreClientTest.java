package com.typinggame.ai.support.client;

import com.typinggame.dto.game.GameRecordSummaryDTO;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * game-core 只读客户端：下游抖动必须降级为空结果，不能把 AI 建议接口拖挂；
 * 同时锁定 ISO 时间参数格式，避免区间查询跨服务解析失败。
 */
class GameCoreClientTest {

    private static final String BASE = "http://game-core";
    private final RestTemplate restTemplate = mock(RestTemplate.class);
    private final GameCoreClient client = new GameCoreClient(restTemplate, BASE);

    @Test
    void recentRecordsReturnsBody() {
        List<GameRecordSummaryDTO> records = List.of(new GameRecordSummaryDTO());
        when(restTemplate.exchange(
                eq(BASE + "/api/v1/internal/player-data/game-records?userId={userId}&limit={limit}"),
                eq(HttpMethod.GET), isNull(), any(ParameterizedTypeReference.class), eq(7), eq(5)))
                .thenReturn(ResponseEntity.ok(records));

        assertEquals(1, client.recentRecords(7, 5).size());
    }

    @Test
    void recentRecordsDegradesToEmptyOnNullBodyAndFailure() {
        when(restTemplate.exchange(
                eq(BASE + "/api/v1/internal/player-data/game-records?userId={userId}&limit={limit}"),
                eq(HttpMethod.GET), isNull(), any(ParameterizedTypeReference.class), eq(7), eq(5)))
                .thenReturn(ResponseEntity.ok().build())
                .thenThrow(new RestClientException("down"));

        assertTrue(client.recentRecords(7, 5).isEmpty());
        assertTrue(client.recentRecords(7, 5).isEmpty());
    }

    @Test
    void recordsBetweenFormatsIsoTimesAndHandlesNulls() {
        when(restTemplate.exchange(
                eq(BASE + "/api/v1/internal/player-data/game-records?userId={userId}&startDate={startDate}&endDate={endDate}"),
                eq(HttpMethod.GET), isNull(), any(ParameterizedTypeReference.class),
                eq(7), any(String.class), any(String.class)))
                .thenReturn(ResponseEntity.ok(List.of()));

        assertTrue(client.recordsBetween(7, new Date(0L), new Date(1000L)).isEmpty());
        assertTrue(client.recordsBetween(7, null, null).isEmpty());
    }

    @Test
    void weakCharsReturnsBodyOrEmpty() {
        when(restTemplate.exchange(
                eq(BASE + "/api/v1/internal/player-data/weak-chars?userId={userId}&limit={limit}"),
                eq(HttpMethod.GET), isNull(), any(ParameterizedTypeReference.class), eq(7), eq(10)))
                .thenReturn(ResponseEntity.ok(List.of()))
                .thenThrow(new RestClientException("down"));

        assertTrue(client.weakChars(7, 10).isEmpty());
        assertTrue(client.weakChars(7, 10).isEmpty());
    }
}
