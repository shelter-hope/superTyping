package com.typinggame.game.domain.game.controller;

import com.typinggame.game.service.InternalAdminService;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 配置域内部管理入口契约：查询透传、更新成功/失败状态码与遗留规则按 URI 取键（只读）。
 */
class GameConfigInternalAdminControllerTest {

    private final InternalAdminService internalAdminService = mock(InternalAdminService.class);
    private GameConfigInternalAdminController controller;

    @BeforeEach
    void setUp() {
        controller = new GameConfigInternalAdminController(internalAdminService);
    }

    @Test
    void systemParamsForwardPaginationAndFilter() {
        when(internalAdminService.getSystemParams(2, 10, "difficulty")).thenReturn(Map.of("total", 1));

        assertEquals(Map.of("total", 1), controller.systemParams(2, 10, "difficulty").getBody().getData());
        verify(internalAdminService).getSystemParams(2, 10, "difficulty");
    }

    @Test
    void monsterQueriesReturnServicePayloads() {
        List<Map<String, Object>> types = List.of(Map.of("id", 1));
        when(internalAdminService.getSystemMonsterTypeConfigs()).thenReturn(types);
        when(internalAdminService.getSystemMonsterCommonConfigs()).thenReturn(List.of());
        when(internalAdminService.getMonsterConfigs()).thenReturn(List.of());

        assertEquals(types, controller.monsterTypes().getBody().getData());
        assertEquals(List.of(), controller.monsterCommons().getBody().getData());
        assertEquals(List.of(), controller.monsterConfigs().getBody().getData());
    }

    @Test
    void updateMonsterConfigDelegatesWithBody() {
        Map<String, Object> body = Map.of("score", 10);

        assertEquals(HttpStatus.OK, controller.updateMonsterConfig("normal", body).getStatusCode());
        verify(internalAdminService).updateMonsterConfig("normal", body);
    }

    @Test
    void updateMonsterTypeReportsMissingRowAsBadRequest() {
        Map<String, Object> body = Map.of("score", 10);
        when(internalAdminService.updateMonsterTypeConfig(1, body)).thenReturn(true);
        when(internalAdminService.updateMonsterTypeConfig(2, body)).thenReturn(false);

        assertEquals(HttpStatus.OK, controller.updateMonsterType(1, body).getStatusCode());
        ResponseEntity<?> missing = controller.updateMonsterType(2, body);
        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatusCode());
        assertEquals("数据不存在", ((com.typinggame.vo.ResultMessage<?>) missing.getBody()).getMsg());
    }

    @Test
    void updateMonsterCommonReportsMissingRowAsBadRequest() {
        Map<String, Object> body = Map.of("speed", 1);
        when(internalAdminService.updateMonsterCommonConfig(1, body)).thenReturn(true);
        when(internalAdminService.updateMonsterCommonConfig(2, body)).thenReturn(false);

        assertEquals(HttpStatus.OK, controller.updateMonsterCommon(1, body).getStatusCode());
        assertEquals(HttpStatus.BAD_REQUEST, controller.updateMonsterCommon(2, body).getStatusCode());
    }

    @Test
    void gameModeConfigPagesForwardFilters() {
        when(internalAdminService.getGameModeConfigs(1, 20)).thenReturn(Map.of("total", 0));
        when(internalAdminService.getUserGameModeConfigs(2, 10, 7, "endless")).thenReturn(Map.of("total", 0));
        when(internalAdminService.getUserMonsterConfigs(2, 10, 7, "normal")).thenReturn(Map.of("total", 0));

        assertEquals(Map.of("total", 0), controller.gameModeConfigs(1, 20).getBody().getData());
        assertEquals(Map.of("total", 0), controller.userGameModeConfigs(2, 10, 7, "endless").getBody().getData());
        assertEquals(Map.of("total", 0), controller.userMonsterConfigs(2, 10, 7, "normal").getBody().getData());

        verify(internalAdminService).getGameModeConfigs(1, 20);
        verify(internalAdminService).getUserGameModeConfigs(2, 10, 7, "endless");
        verify(internalAdminService).getUserMonsterConfigs(2, 10, 7, "normal");
    }

    @Test
    void updateGameModeConfigDelegates() {
        Map<String, Object> body = Map.of("enabled", true);

        controller.updateGameModeConfig(3, body);

        verify(internalAdminService).updateGameModeConfig(3, body);
    }

    @Test
    void legacyRulesReadKeyFromRequestUri() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn("/api/v1/internal/admin/difficulty-params");
        when(internalAdminService.getRules("difficulty-params")).thenReturn(Map.of("ruleKey", "difficulty-params"));

        assertEquals("difficulty-params", controller.rules(request).getBody().getData().get("ruleKey"));
    }

    @Test
    void legacyRuleWriteDelegatesAndReturnsTrue() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn("/api/v1/internal/admin/character-rules");
        Map<String, Object> body = Map.of("items", List.of());

        ResponseEntity<?> response = controller.saveRules(request, body);

        assertEquals(Boolean.TRUE, ((com.typinggame.vo.ResultMessage<?>) response.getBody()).getData());
        verify(internalAdminService).saveRules("character-rules", body);
    }

    @Test
    void unusedQueryFieldsStayUnsetWhenNotProvided() {
        when(internalAdminService.getRules(eq("movement-rules"))).thenReturn(Map.of());
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn("/api/v1/internal/admin/movement-rules");

        assertNull(controller.rules(request).getBody().getData().get("total"));
        verify(internalAdminService).getRules("movement-rules");
    }
}
