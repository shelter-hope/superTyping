package com.typinggame.game.domain.record.controller;

import com.typinggame.game.service.InternalAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 记录域 internal admin 入口：查询/修补/删除透传，缺失记录返回 400。
 * 网关对 /internal/ 一律 404，本类仅服务间可达。
 */
class RecordInternalAdminControllerTest {

    private final InternalAdminService internalAdminService = mock(InternalAdminService.class);
    private RecordInternalAdminController controller;

    @BeforeEach
    void setUp() {
        controller = new RecordInternalAdminController(internalAdminService);
    }

    @Test
    void queriesPassFiltersThrough() {
        Map<String, Object> page = Map.of("total", 0);
        when(internalAdminService.getGameRecords(1, 20, 7, "endless")).thenReturn(page);
        when(internalAdminService.getMonsterData(9, 1, 100)).thenReturn(page);
        when(internalAdminService.getStringParents(2, 10, 7)).thenReturn(page);

        assertEquals(page, controller.gameRecords(1, 20, 7, "endless").getBody().getData());
        assertEquals(page, controller.monsterData(9, 1, 100).getBody().getData());
        assertEquals(page, controller.stringParents(2, 10, 7).getBody().getData());
    }

    @Test
    void updateRecordReturnsOkOrBadRequest() {
        Map<String, Object> updates = Map.of("totalScore", 10);
        when(internalAdminService.updateGameRecord(1, updates)).thenReturn(true);
        when(internalAdminService.updateGameRecord(2, updates)).thenReturn(false);

        assertEquals(HttpStatus.OK, controller.updateGameRecord(1, updates).getStatusCode());
        ResponseEntity<?> missing = controller.updateGameRecord(2, updates);
        assertEquals(HttpStatus.BAD_REQUEST, missing.getStatusCode());
        assertEquals("记录不存在", ((com.typinggame.vo.ResultMessage<?>) missing.getBody()).getMsg());
    }

    @Test
    void deletesDelegate() {
        controller.deleteGameRecord(5);
        controller.deleteUserGameData(7);

        verify(internalAdminService).deleteGameRecord(5);
        verify(internalAdminService).deleteUserGameData(7);
    }
}
