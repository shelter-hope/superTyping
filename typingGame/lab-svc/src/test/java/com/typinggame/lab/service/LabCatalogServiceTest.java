package com.typinggame.lab.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.lab.config.LabNotFoundException;
import com.typinggame.lab.dto.AlgorithmUpdateRequest;
import com.typinggame.lab.dto.AlgorithmView;
import com.typinggame.lab.dto.PresetRequest;
import com.typinggame.lab.dto.PresetView;
import com.typinggame.lab.entity.LabAlgorithm;
import com.typinggame.lab.entity.LabPreset;
import com.typinggame.lab.repository.LabAlgorithmRepository;
import com.typinggame.lab.repository.LabPresetRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 实验室目录服务护栏：种子幂等、预设归属校验、系统预设隔离、算法局部更新与参数校验失败路径。
 */
class LabCatalogServiceTest {

    private final LabAlgorithmRepository algorithms = mock(LabAlgorithmRepository.class);
    private final LabPresetRepository presets = mock(LabPresetRepository.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private LabCatalogService service;

    @BeforeEach
    void setUp() {
        service = new LabCatalogService(algorithms, presets, objectMapper);
    }

    @Test
    void ensureSeedCreatesFourAlgorithmsAndPresets() {
        when(algorithms.findById(any())).thenReturn(Optional.empty());
        when(presets.existsByUserIdIsNullAndAlgorithmIdAndName(any(), any())).thenReturn(false);
        when(algorithms.save(any(LabAlgorithm.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.ensureSeed();

        ArgumentCaptor<LabAlgorithm> captor = ArgumentCaptor.forClass(LabAlgorithm.class);
        verify(algorithms, times(4)).save(captor.capture());
        assertEquals(List.of("boids", "pso", "ant-colony", "genetic"),
                captor.getAllValues().stream().map(LabAlgorithm::getId).toList());
        verify(presets, times(4)).save(any(LabPreset.class));
    }

    @Test
    void ensureSeedSkipsAlgorithmsThatAlreadyExist() {
        when(algorithms.findById(any())).thenReturn(Optional.empty());
        when(algorithms.findById("boids")).thenReturn(Optional.of(algorithm("boids", true)));
        when(presets.existsByUserIdIsNullAndAlgorithmIdAndName(eq("boids"), any())).thenReturn(true);
        when(algorithms.save(any(LabAlgorithm.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.ensureSeed();

        ArgumentCaptor<LabAlgorithm> captor = ArgumentCaptor.forClass(LabAlgorithm.class);
        verify(algorithms, times(3)).save(captor.capture());
        assertFalse(captor.getAllValues().stream().anyMatch(row -> "boids".equals(row.getId())));
    }

    @Test
    void publicAlgorithmsMapsFieldsWithDefaults() {
        LabAlgorithm algorithm = algorithm("boids", true);
        algorithm.setSortOrder(null);
        algorithm.setSchemaVersion(null);
        when(algorithms.findByEnabledTrueOrderBySortOrderAscIdAsc()).thenReturn(List.of(algorithm));

        List<AlgorithmView> views = service.publicAlgorithms();

        assertEquals(1, views.size());
        AlgorithmView view = views.get(0);
        assertEquals("boids", view.id());
        assertTrue(view.enabled());
        assertEquals(0, view.sortOrder());
        assertEquals(1, view.schemaVersion());
        assertEquals(80, view.defaultParams().get("count"));
    }

    @Test
    void allAlgorithmsIncludesDisabledOnes() {
        LabAlgorithm disabled = algorithm("pso", false);
        when(algorithms.findAllByOrderBySortOrderAscIdAsc()).thenReturn(List.of(disabled));

        List<AlgorithmView> views = service.allAlgorithms();

        assertFalse(views.get(0).enabled());
    }

    @Test
    void visiblePresetsPassesBlankAlgorithmAsNull() {
        when(presets.findVisible(null)).thenReturn(List.of(preset(1L, 7, "boids", true)));

        List<PresetView> views = service.visiblePresets("  ");

        assertEquals(1, views.size());
        verify(presets).findVisible(null);
    }

    @Test
    void myPresetsRoutesByAlgorithmFilter() {
        when(presets.findByUserIdOrderByIdAsc(7)).thenReturn(List.of(preset(1L, 7, "boids", false)));
        when(presets.findByUserIdAndAlgorithmIdOrderByIdAsc(7, "pso"))
                .thenReturn(List.of(preset(2L, 7, "pso", false)));

        assertEquals("boids", service.myPresets(7, null).get(0).algorithmId());
        assertEquals("pso", service.myPresets(7, "pso").get(0).algorithmId());
    }

    @Test
    void systemPresetsReadsRowsWithoutOwner() {
        when(presets.findByUserIdIsNullOrderByIdAsc()).thenReturn(List.of(preset(3L, null, "boids", true)));

        PresetView view = service.systemPresets().get(0);

        assertTrue(view.system());
        assertTrue(view.isPublic());
    }

    @Test
    void createUserPresetPersistsNormalizedParams() {
        when(algorithms.findById("boids")).thenReturn(Optional.of(algorithm("boids", true)));
        when(presets.save(any(LabPreset.class))).thenAnswer(invocation -> {
            LabPreset row = invocation.getArgument(0);
            row.setId(55L);
            return row;
        });

        PresetView view = service.createUserPreset(7,
                new PresetRequest(" boids ", "  我的鸟群  ", boidsParams(), true));

        assertEquals(55L, view.id());
        assertEquals(7, view.userId());
        assertEquals("boids", view.algorithmId());
        assertEquals("我的鸟群", view.name());
        assertTrue(view.isPublic());
        assertFalse(view.system());
        assertEquals(80, view.params().get("count"));
    }

    @Test
    void createSystemPresetForcesPublicAndNullOwner() {
        when(algorithms.findById("boids")).thenReturn(Optional.of(algorithm("boids", true)));
        when(presets.save(any(LabPreset.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PresetView view = service.createSystemPreset(
                new PresetRequest("boids", "课堂演示", boidsParams(), false));

        assertTrue(view.system());
        assertTrue(view.isPublic());
        assertNull(view.userId());
    }

    @Test
    void createUserPresetRejectsUnknownOrDisabledAlgorithm() {
        when(algorithms.findById("unknown")).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.createUserPreset(7,
                new PresetRequest("unknown", "预设", boidsParams(), false)));

        when(algorithms.findById("pso")).thenReturn(Optional.of(algorithm("pso", false)));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.createUserPreset(7, new PresetRequest("pso", "预设", psoParams(), false)));
        assertEquals("算法已停用", error.getMessage());
    }

    @Test
    void createSystemPresetAllowsDisabledAlgorithm() {
        when(algorithms.findById("pso")).thenReturn(Optional.of(algorithm("pso", false)));
        when(presets.save(any(LabPreset.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PresetView view = service.createSystemPreset(new PresetRequest("pso", "系统", psoParams(), true));

        assertEquals("pso", view.algorithmId());
    }

    @Test
    void createPresetRejectsInvalidParamsAndBlankNames() {
        when(algorithms.findById("boids")).thenReturn(Optional.of(algorithm("boids", true)));

        Map<String, Object> tooFast = boidsParams();
        tooFast.put("maxSpeed", 99);
        IllegalArgumentException range = assertThrows(IllegalArgumentException.class,
                () -> service.createUserPreset(7, new PresetRequest("boids", "预设", tooFast, false)));
        assertEquals("maxSpeed 超出区间 [0.2, 8.0]", range.getMessage());

        IllegalArgumentException blank = assertThrows(IllegalArgumentException.class,
                () -> service.createUserPreset(7, new PresetRequest("boids", " ", boidsParams(), false)));
        assertEquals("名称不能为空", blank.getMessage());

        IllegalArgumentException longName = assertThrows(IllegalArgumentException.class,
                () -> service.createUserPreset(7, new PresetRequest("boids", "x".repeat(101), boidsParams(), false)));
        assertEquals("名称不能超过 100 字", longName.getMessage());
    }

    @Test
    void createPresetRejectsUnserializableParams() {
        when(algorithms.findById("boids")).thenReturn(Optional.of(algorithm("boids", true)));
        Map<String, Object> selfReferencing = new HashMap<>(boidsParams());
        selfReferencing.put("self", selfReferencing);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.createUserPreset(7, new PresetRequest("boids", "预设", selfReferencing, false)));
        assertEquals("参数无法序列化", error.getMessage());
        verify(presets, never()).save(any(LabPreset.class));
    }

    @Test
    void updateUserPresetChecksOwnershipBeforeWriting() {
        LabPreset own = preset(5L, 7, "boids", false);
        when(presets.findById(5L)).thenReturn(Optional.of(own));
        when(presets.findById(6L)).thenReturn(Optional.of(preset(6L, 8, "boids", false)));
        when(presets.findById(7L)).thenReturn(Optional.of(preset(7L, null, "boids", true)));
        when(algorithms.findById("boids")).thenReturn(Optional.of(algorithm("boids", true)));
        when(presets.save(any(LabPreset.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PresetView view = service.updateUserPreset(7, 5L,
                new PresetRequest("boids", "改名", boidsParams(), false));
        assertEquals("改名", view.name());

        assertEquals("只能修改自己的预设", assertThrows(IllegalArgumentException.class,
                () -> service.updateUserPreset(7, 6L, new PresetRequest("boids", "x", boidsParams(), false))).getMessage());
        assertEquals("只能修改自己的预设", assertThrows(IllegalArgumentException.class,
                () -> service.updateUserPreset(7, 7L, new PresetRequest("boids", "x", boidsParams(), false))).getMessage());
        assertThrows(LabNotFoundException.class,
                () -> service.updateUserPreset(7, 99L, new PresetRequest("boids", "x", boidsParams(), false)));
    }

    @Test
    void deleteUserPresetOnlyDeletesOwnRows() {
        LabPreset own = preset(5L, 7, "boids", false);
        when(presets.findById(5L)).thenReturn(Optional.of(own));
        when(presets.findById(6L)).thenReturn(Optional.of(preset(6L, 8, "boids", false)));

        service.deleteUserPreset(7, 5L);
        verify(presets).delete(own);

        assertEquals("只能删除自己的预设", assertThrows(IllegalArgumentException.class,
                () -> service.deleteUserPreset(7, 6L)).getMessage());
        assertThrows(LabNotFoundException.class, () -> service.deleteUserPreset(7, 99L));
    }

    @Test
    void deleteSystemPresetRejectsUserOwnedRows() {
        LabPreset system = preset(5L, null, "boids", true);
        when(presets.findById(5L)).thenReturn(Optional.of(system));
        when(presets.findById(6L)).thenReturn(Optional.of(preset(6L, 7, "boids", false)));

        service.deleteSystemPreset(5L);
        verify(presets).delete(system);

        assertEquals("只能删除系统预设", assertThrows(IllegalArgumentException.class,
                () -> service.deleteSystemPreset(6L)).getMessage());
        assertThrows(LabNotFoundException.class, () -> service.deleteSystemPreset(99L));
    }

    @Test
    void updateAlgorithmAppliesOnlyProvidedFields() {
        LabAlgorithm algorithm = algorithm("boids", true);
        algorithm.setDefaultParams("{\"count\":80,\"visionRadius\":40}");
        when(algorithms.findById("boids")).thenReturn(Optional.of(algorithm));
        when(algorithms.save(any(LabAlgorithm.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Map<String, Object> params = boidsParams();

        AlgorithmView view = service.updateAlgorithm("boids",
                new AlgorithmUpdateRequest(" 新名字 ", "新描述", false, 9, params, 2));

        assertEquals("新名字", view.name());
        assertEquals("新描述", view.description());
        assertFalse(view.enabled());
        assertEquals(9, view.sortOrder());
        assertEquals(2, view.schemaVersion());
        assertEquals(80, view.defaultParams().get("count"));
        verify(algorithms).save(algorithm);
    }

    @Test
    void updateAlgorithmKeepsFieldsWhenRequestIsNull() {
        LabAlgorithm algorithm = algorithm("pso", true);
        when(algorithms.findById("pso")).thenReturn(Optional.of(algorithm));
        when(algorithms.save(any(LabAlgorithm.class))).thenAnswer(invocation -> invocation.getArgument(0));

        AlgorithmView view = service.updateAlgorithm("pso",
                new AlgorithmUpdateRequest(null, null, null, null, null, null));

        assertEquals("PSO 粒子群", view.name());
        assertTrue(view.enabled());
    }

    @Test
    void updateAlgorithmRejectsUnknownAlgorithmAndInvalidParams() {
        when(algorithms.findById("missing")).thenReturn(Optional.empty());
        assertThrows(LabNotFoundException.class, () -> service.updateAlgorithm("missing",
                new AlgorithmUpdateRequest(null, null, null, null, null, null)));

        when(algorithms.findById("boids")).thenReturn(Optional.of(algorithm("boids", true)));
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.updateAlgorithm("boids",
                        new AlgorithmUpdateRequest("x".repeat(101), null, null, null, null, null)));
        assertEquals("名称不能超过 100 字", error.getMessage());

        Map<String, Object> missingKey = new HashMap<>();
        assertThrows(IllegalArgumentException.class, () -> service.updateAlgorithm("boids",
                new AlgorithmUpdateRequest(null, null, null, null, missingKey, null)));
    }

    @Test
    void invalidStoredJsonSurfacesAsReadableError() {
        LabAlgorithm broken = algorithm("boids", true);
        broken.setDefaultParams("not-json");
        when(algorithms.findAllByOrderBySortOrderAscIdAsc()).thenReturn(List.of(broken));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, service::allAlgorithms);
        assertEquals("参数 JSON 无法解析", error.getMessage());
    }

    private LabAlgorithm algorithm(String id, boolean enabled) {
        LabAlgorithm algorithm = new LabAlgorithm();
        algorithm.setId(id);
        algorithm.setName("boids".equals(id) ? "Boids 鸟群" : "PSO 粒子群");
        algorithm.setDescription("描述");
        algorithm.setEnabled(enabled);
        algorithm.setSortOrder(1);
        algorithm.setDefaultParams("{\"count\":80,\"visionRadius\":40}");
        algorithm.setSchemaVersion(1);
        return algorithm;
    }

    private LabPreset preset(Long id, Integer userId, String algorithmId, boolean isPublic) {
        LabPreset preset = new LabPreset();
        preset.setId(id);
        preset.setUserId(userId);
        preset.setAlgorithmId(algorithmId);
        preset.setName("预设" + id);
        preset.setParams("{\"count\":80}");
        preset.setIsPublic(isPublic);
        return preset;
    }

    private Map<String, Object> boidsParams() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("count", 80);
        params.put("visionRadius", 40);
        params.put("visionAngle", Math.PI);
        params.put("maxSpeed", 2.2);
        params.put("maxForce", 0.05);
        params.put("separation", 1.4);
        params.put("alignment", 0.8);
        params.put("cohesion", 0.6);
        return params;
    }

    private Map<String, Object> psoParams() {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("count", 80);
        params.put("inertia", 0.7);
        params.put("cognitive", 1.4);
        params.put("social", 1.4);
        params.put("maxSpeed", 3);
        return params;
    }
}
