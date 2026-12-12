package com.typinggame.civ.controller;

import com.typinggame.civ.dto.CivTreeView;
import com.typinggame.civ.service.CivTreeService;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 文明树公开接口：只做快照透传，不引入鉴权上下文或额外加工。
 */
class CivControllerTest {

    private final CivTreeService treeService = mock(CivTreeService.class);
    private final CivController controller = new CivController(treeService);

    @Test
    void treeReturnsServiceSnapshot() {
        CivTreeView view = new CivTreeView(List.of(), List.of(), List.of());
        when(treeService.tree()).thenReturn(view);

        ResponseEntity<ResultMessage<CivTreeView>> response = controller.tree();

        assertEquals(200, response.getStatusCode().value());
        assertEquals(200, response.getBody().getCode());
        assertSame(view, response.getBody().getData());
        verify(treeService).tree();
    }
}
