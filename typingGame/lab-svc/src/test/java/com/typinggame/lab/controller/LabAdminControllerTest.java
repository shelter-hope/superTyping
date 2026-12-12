package com.typinggame.lab.controller;

import com.typinggame.lab.dto.AlgorithmUpdateRequest;
import com.typinggame.lab.dto.PresetRequest;
import com.typinggame.lab.service.LabCatalogService;
import com.typinggame.lab.service.LabRunService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Lab 内部管理接口：只做转发与出参包装，路径挂在 /api/v1/internal/admin/lab。
 */
class LabAdminControllerTest {

    private final LabCatalogService catalog = mock(LabCatalogService.class);
    private final LabRunService runs = mock(LabRunService.class);
    private final LabAdminController controller = new LabAdminController(catalog, runs);

    @Test
    void algorithmEndpointsDelegate() {
        AlgorithmUpdateRequest request = new AlgorithmUpdateRequest(
                "新名字", "描述", true, 2, Map.of("count", 80), 1);
        when(catalog.allAlgorithms()).thenReturn(List.of());
        when(catalog.systemPresets()).thenReturn(List.of());

        assertTrue(controller.algorithms().getBody().getData().isEmpty());
        assertTrue(controller.presets().getBody().getData().isEmpty());
        controller.update("pso", request);
        verify(catalog).updateAlgorithm("pso", request);
    }

    @Test
    void presetWritesGoToSystemScope() {
        PresetRequest request = new PresetRequest("pso", "系统预设", Map.of("count", 80), true);
        controller.create(request);
        ResponseEntity<?> deleted = controller.delete(5L);

        verify(catalog).createSystemPreset(request);
        verify(catalog).deleteSystemPreset(5L);
        assertEquals(HttpStatus.OK, deleted.getStatusCode());
    }

    @Test
    void searchRunsPassesAllFilters() {
        when(runs.adminSearch(8, "pso", "2026-01-01", "2026-02-01", 1, 20)).thenReturn(Page.empty());

        assertTrue(controller.searchRuns(8, "pso", "2026-01-01", "2026-02-01", 1, 20)
                .getBody().getData().isEmpty());
    }
}
