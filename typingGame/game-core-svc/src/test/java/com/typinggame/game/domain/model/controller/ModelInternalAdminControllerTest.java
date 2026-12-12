package com.typinggame.game.domain.model.controller;

import com.typinggame.game.service.InternalAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 模型域 internal admin 入口：分页查询/按模式参数/更新失败语义透传。
 */
class ModelInternalAdminControllerTest {

    private final InternalAdminService internalAdminService = mock(InternalAdminService.class);
    private ModelInternalAdminController controller;

    @BeforeEach
    void setUp() {
        controller = new ModelInternalAdminController(internalAdminService);
    }

    @Test
    void modelQueriesForwardPaging() {
        Map<String, Object> page = Map.of("total", 0);
        when(internalAdminService.getModelConstants(1, 20)).thenReturn(page);
        when(internalAdminService.getModelInitParams(2, 50)).thenReturn(page);
        when(internalAdminService.getModelInitParamsByMode("endless")).thenReturn(List.of(Map.of("id", 1)));

        assertEquals(page, controller.modelConstants(1, 20).getBody().getData());
        assertEquals(page, controller.modelInitParams(2, 50).getBody().getData());
        assertEquals(1, controller.modelInitParamsByMode("endless").getBody().getData().size());
    }

    @Test
    void updateModelConstantReturnsBadRequestWhenMissing() {
        Map<String, Object> body = Map.of("value", 1);
        when(internalAdminService.updateModelConstant(1, body)).thenReturn(true);
        when(internalAdminService.updateModelConstant(2, body)).thenReturn(false);

        assertEquals(HttpStatus.OK, controller.updateModelConstant(1, body).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, controller.updateModelConstant(2, body).getStatusCode());
    }

    @Test
    void updateModelInitParamReturnsBadRequestWhenMissing() {
        Map<String, Object> body = Map.of("value", 1);
        when(internalAdminService.updateModelInitParam(1, body)).thenReturn(true);
        when(internalAdminService.updateModelInitParam(2, body)).thenReturn(false);

        assertEquals(HttpStatus.OK, controller.updateModelInit(1, body).getStatusCode());
        ResponseEntity<?> missing = controller.updateModelInit(2, body);
        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatusCode());
        assertEquals("数据不存在", ((com.typinggame.vo.ResultMessage<?>) missing.getBody()).getMsg());
    }

    @Test
    void adaptLogQueriesForwardFilters() {
        Map<String, Object> page = Map.of("total", 0);
        when(internalAdminService.getAdaptLogs(1, 20, 7, "endless", "2026-01-01", "2026-01-02")).thenReturn(page);
        when(internalAdminService.getAdaptLogTrend(7, "endless", "2026-01-01", "2026-01-02"))
                .thenReturn(List.of(Map.of("date", "2026-01-01")));
        when(internalAdminService.getUserModelParams(3, 10, 7, "endless")).thenReturn(page);

        assertEquals(page, controller.adaptLogs(1, 20, 7, "endless", "2026-01-01", "2026-01-02").getBody().getData());
        assertEquals(1, controller.adaptLogTrend(7, "endless", "2026-01-01", "2026-01-02").getBody().getData().size());
        assertEquals(page, controller.userModelParams(3, 10, 7, "endless").getBody().getData());

        verify(internalAdminService).getAdaptLogs(1, 20, 7, "endless", "2026-01-01", "2026-01-02");
    }
}
