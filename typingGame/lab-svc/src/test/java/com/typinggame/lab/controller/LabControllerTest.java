package com.typinggame.lab.controller;

import com.typinggame.lab.dto.LabRunRequest;
import com.typinggame.lab.dto.LabRunView;
import com.typinggame.lab.dto.PresetRequest;
import com.typinggame.lab.service.LabCatalogService;
import com.typinggame.lab.service.LabRunService;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Lab 工作台公开接口：用户身份只取自安全上下文，目录/预设/运行全部委托领域服务。
 */
class LabControllerTest {

    private final LabCatalogService catalog = mock(LabCatalogService.class);
    private final LabRunService runs = mock(LabRunService.class);
    private final LabController controller = new LabController(catalog, runs);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void loginAs(int userId) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(String.valueOf(userId), null, List.of()));
    }

    @Test
    void catalogEndpointsDelegate() {
        when(catalog.publicAlgorithms()).thenReturn(List.of());
        when(catalog.visiblePresets("pso")).thenReturn(List.of());
        loginAs(3);

        assertTrue(controller.algorithms().getBody().getData().isEmpty());
        assertTrue(controller.presets("pso").getBody().getData().isEmpty());
        assertTrue(controller.mine(null).getBody().getData().isEmpty());
        verify(catalog).myPresets(3, null);
    }

    @Test
    void presetWritesUseCurrentUser() {
        loginAs(3);
        PresetRequest request = new PresetRequest("pso", "我的", Map.of("count", 80), false);

        controller.create(request);
        controller.update(5L, request);
        ResponseEntity<ResultMessage<Void>> deleted = controller.delete(5L);

        verify(catalog).createUserPreset(3, request);
        verify(catalog).updateUserPreset(3, 5L, request);
        verify(catalog).deleteUserPreset(3, 5L);
        assertEquals(200, deleted.getBody().getCode());
    }

    @Test
    void runEndpointsUseCurrentUserAndBody() {
        loginAs(3);
        LabRunRequest request = new LabRunRequest("pso", null, 1, null, null, 1,
                Map.of("count", 80), null, null, null, null, null, null, null, null);
        Page<LabRunView> empty = Page.empty();
        when(runs.list(3, null, 0, 20)).thenReturn(empty);

        controller.createRun(request);
        controller.updateRun(8L, request);
        assertTrue(controller.listRuns(null, 0, 20).getBody().getData().isEmpty());
        controller.getRun(8L);
        ResponseEntity<ResultMessage<Void>> deleted = controller.deleteRun(8L);

        verify(runs).create(3, request);
        verify(runs).update(3, 8L, request);
        verify(runs).get(3, 8L);
        verify(runs).delete(3, 8L);
        assertEquals(200, deleted.getBody().getCode());
    }

    @Test
    void forkPresetPassesOptionalName() {
        loginAs(3);

        controller.forkPreset(5L, null);
        controller.forkPreset(6L, Map.of("name", "我的预设"));

        verify(runs).forkPreset(3, 5L, null);
        verify(runs).forkPreset(3, 6L, "我的预设");
        assertNull(controller.forkPreset(7L, null).getBody().getData());
    }

    @Test
    void missingAuthenticationFailsExplicitly() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> controller.listRuns(null, 0, 20));

        assertEquals("未登录", error.getMessage());
    }
}
