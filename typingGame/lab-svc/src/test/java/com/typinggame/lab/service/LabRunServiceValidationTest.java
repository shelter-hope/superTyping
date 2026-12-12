package com.typinggame.lab.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.lab.config.LabNotFoundException;
import com.typinggame.lab.dto.LabRunRequest;
import com.typinggame.lab.dto.LabRunView;
import com.typinggame.lab.dto.PresetRequest;
import com.typinggame.lab.entity.LabAlgorithm;
import com.typinggame.lab.entity.LabRun;
import com.typinggame.lab.repository.LabAlgorithmRepository;
import com.typinggame.lab.repository.LabRunRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 实验记录的写路径护栏：必填校验、状态/时长/体积限制、指标降采样、
 * 时间窗解析与预设派生规则，都是客户端可直接触达的边界。
 */
class LabRunServiceValidationTest {

    private final LabRunRepository runs = mock(LabRunRepository.class);
    private final LabAlgorithmRepository algorithms = mock(LabAlgorithmRepository.class);
    private final LabCatalogService catalog = mock(LabCatalogService.class);
    private final LabRunService service =
            new LabRunService(runs, algorithms, catalog, new ObjectMapper());

    private void stubPso() {
        LabAlgorithm algorithm = new LabAlgorithm();
        algorithm.setId("pso");
        algorithm.setEnabled(true);
        algorithm.setSchemaVersion(1);
        algorithm.setDefaultParams("{}");
        when(algorithms.findById("pso")).thenReturn(Optional.of(algorithm));
    }

    private static Map<String, Object> psoParams() {
        return Map.of("count", 80, "inertia", 0.7, "cognitive", 1.4, "social", 1.4, "maxSpeed", 3);
    }

    private LabRunRequest request(String algorithmId, Integer seed, Map<String, Object> params,
                                  String status, Integer durationMs, Map<String, Object> metrics) {
        return new LabRunRequest(algorithmId, null, null, "标题", null, seed, params, null,
                status, null, null, durationMs, null, metrics, null);
    }

    @Test
    void createRejectsMissingOrIllegalFields() {
        stubPso();

        assertEquals("请求体不能为空",
                assertThrows(IllegalArgumentException.class, () -> service.create(3, null)).getMessage());
        assertEquals("algorithmId 必填", assertThrows(IllegalArgumentException.class,
                () -> service.create(3, request(null, 5, psoParams(), null, null, null))).getMessage());
        assertEquals("seed 必填", assertThrows(IllegalArgumentException.class,
                () -> service.create(3, request("pso", null, psoParams(), null, null, null))).getMessage());
        assertEquals("params 必填", assertThrows(IllegalArgumentException.class,
                () -> service.create(3, request("pso", 5, Map.of(), null, null, null))).getMessage());
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> service.create(3, request("pso", 5, psoParams(), "paused", null, null)))
                .getMessage().contains("status"));
        assertEquals("durationMs 不能为负", assertThrows(IllegalArgumentException.class,
                () -> service.create(3, request("pso", 5, psoParams(), null, -1, null))).getMessage());
        verify(runs, never()).save(any());
    }

    @Test
    void oversizedMetricsAreRejectedBeforePersist() {
        stubPso();
        Map<String, Object> metrics = Map.of("blob", "x".repeat(250_000));

        assertEquals("metrics 过大，请先降采样", assertThrows(IllegalArgumentException.class,
                () -> service.create(3, request("pso", 5, psoParams(), null, null, metrics)))
                .getMessage());
        verify(runs, never()).save(any());
    }

    @Test
    void sanitizeMetricsTrimsSeriesAndTimeline() {
        stubPso();
        when(runs.save(any(LabRun.class))).thenAnswer(invocation -> {
            LabRun saved = invocation.getArgument(0);
            saved.setId(9L);
            return saved;
        });
        Map<Object, Object> series = new HashMap<>();
        series.put(null, List.of(1));
        series.put("g", IntStream.range(0, 300).boxed().toList());
        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("maxPoints", "not-a-number");
        metrics.put("series", series);
        metrics.put("t", IntStream.range(0, 300).boxed().toList());

        LabRunView view = service.create(3, request("pso", 5, psoParams(), null, null, metrics));

        assertEquals(240, view.metrics().get("maxPoints"));
        Map<?, ?> trimmedSeries = (Map<?, ?>) view.metrics().get("series");
        assertEquals(1, trimmedSeries.size());
        assertEquals(240, ((List<?>) trimmedSeries.get("g")).size());
        assertEquals(240, ((List<?>) view.metrics().get("t")).size());
    }

    @Test
    void updateOnlyAppliesProvidedFields() {
        stubPso();
        LabRun existing = new LabRun();
        existing.setId(4L);
        existing.setUserId(3);
        existing.setAlgorithmId("pso");
        existing.setPluginId("pso");
        existing.setSchemaVersion(1);
        existing.setTitle("旧标题");
        existing.setNotes("旧备注");
        existing.setSeed(5);
        existing.setParamsJson("{\"count\":80}");
        existing.setMetricsJson("{\"x\":1}");
        existing.setStatus("running");
        existing.setStartedAt(LocalDateTime.of(2026, 1, 1, 9, 0, 0));
        when(runs.findByIdAndUserId(4L, 3)).thenReturn(Optional.of(existing));
        when(runs.save(existing)).thenReturn(existing);
        LabRunRequest update = new LabRunRequest("pso", " ", null, "t".repeat(130), null, null,
                null, null, null, "2026-01-01 10:00:00", null, 500, Map.of("s", 1), null, null);

        LabRunView view = service.update(3, 4L, update);

        assertEquals(120, view.title().length());
        assertEquals("running", view.status());
        assertEquals(5, view.seed().intValue());
        assertEquals("旧备注", view.notes());
        assertEquals(500, view.durationMs().intValue());
        assertEquals("2026-01-01T10:00", view.startedAt());
        assertEquals(1, view.summary().get("s"));
        assertEquals(1, view.metrics().get("x"));
    }

    @Test
    void adminSearchParsesTimeWindowAndClampsPaging() {
        when(runs.adminSearch(eq(8), eq("pso"), any(), any(), any(Pageable.class)))
                .thenReturn(Page.empty());

        service.adminSearch(8, " pso ", "2026-01-01 10:00:00", "2026-01-02T03:00:00Z", -1, 100);

        ArgumentCaptor<LocalDateTime> from = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> to = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(runs).adminSearch(eq(8), eq("pso"), from.capture(), to.capture(), pageable.capture());
        assertEquals(LocalDateTime.of(2026, 1, 1, 10, 0), from.getValue());
        assertEquals(LocalDateTime.of(2026, 1, 2, 3, 0), to.getValue());
        assertEquals(PageRequest.of(0, 50), pageable.getValue());
    }

    @Test
    void adminSearchRejectsInvalidTime() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.adminSearch(8, null, "abc", null, 0, 20));

        assertEquals("时间格式无效: abc", error.getMessage());
    }

    @Test
    void forkPresetFallsBackToTitleOrGeneratedName() {
        LabRun run = new LabRun();
        run.setId(5L);
        run.setAlgorithmId("pso");
        run.setTitle("  ");
        run.setParamsJson("{\"count\":80}");
        when(runs.findByIdAndUserId(5L, 3)).thenReturn(Optional.of(run));
        LabRun named = new LabRun();
        named.setId(6L);
        named.setAlgorithmId("pso");
        named.setTitle("旧标题");
        named.setParamsJson("{\"count\":80}");
        when(runs.findByIdAndUserId(6L, 3)).thenReturn(Optional.of(named));

        service.forkPreset(3, 5L, null);
        service.forkPreset(3, 6L, "  我的预设  ");

        ArgumentCaptor<PresetRequest> requests = ArgumentCaptor.forClass(PresetRequest.class);
        verify(catalog, org.mockito.Mockito.times(2)).createUserPreset(eq(3), requests.capture());
        assertEquals("来自实验 5", requests.getAllValues().get(0).name());
        assertEquals("我的预设", requests.getAllValues().get(1).name());
        assertEquals(80, requests.getAllValues().get(0).params().get("count"));
    }

    @Test
    void invalidStoredJsonAndMissingRunAreHandled() {
        LabRun broken = new LabRun();
        broken.setId(7L);
        broken.setAlgorithmId("pso");
        broken.setParamsJson("{bad");
        when(runs.findByIdAndUserId(7L, 3)).thenReturn(Optional.of(broken));

        assertTrue(service.get(3, 7L).params().isEmpty());
        assertThrows(LabNotFoundException.class, () -> service.get(3, 404L));
    }
}
