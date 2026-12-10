package com.typinggame.civ.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.civ.dto.CivTreeView;
import com.typinggame.civ.dto.MaterialView;
import com.typinggame.civ.entity.CivDomain;
import com.typinggame.civ.entity.CivEra;
import com.typinggame.civ.entity.CivTechNode;
import com.typinggame.civ.repository.CivDomainRepository;
import com.typinggame.civ.repository.CivEraRepository;
import com.typinggame.civ.repository.CivTechNodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 文明树只读服务的三层行为护栏：空库返回空快照、正常数据正确映射 JSON 字段、
 * 单条脏 JSON 只降级该字段而不拖垮整棵树；种子灌库只在 era 表为空时执行，
 * 并发写入冲突由调用方降级为跳过而不是启动失败。
 * 这些行为决定前端首屏是否可用，且不依赖数据库即可验证。
 */
@ExtendWith(MockitoExtension.class)
class CivTreeServiceTest {

    @Mock
    private CivEraRepository eraRepository;

    @Mock
    private CivDomainRepository domainRepository;

    @Mock
    private CivTechNodeRepository nodeRepository;

    @Mock
    private CivSeedWriter seedWriter;

    private CivTreeService service;

    @BeforeEach
    void setUp() {
        service = new CivTreeService(eraRepository, domainRepository, nodeRepository, seedWriter, new ObjectMapper());
    }

    @Test
    void treeReturnsEmptySnapshotWhenDatabaseIsEmpty() {
        when(eraRepository.findAllByOrderBySortOrderAsc()).thenReturn(List.of());
        when(domainRepository.findAllByOrderBySortOrderAsc()).thenReturn(List.of());
        when(nodeRepository.findAllByOrderBySortOrderAsc()).thenReturn(List.of());

        CivTreeView view = service.tree();

        assertThat(view.eras()).isEmpty();
        assertThat(view.domains()).isEmpty();
        assertThat(view.nodes()).isEmpty();
    }

    @Test
    void treeMapsEntitiesAndParsesJsonFields() {
        when(eraRepository.findAllByOrderBySortOrderAsc())
                .thenReturn(List.of(era("ancient", "原始时代", -10000, -3000)));
        when(domainRepository.findAllByOrderBySortOrderAsc())
                .thenReturn(List.of(domain("fundamental", "基础科学")));
        CivTechNode node = node("mathematics", "ancient", "fundamental", 500);
        node.setMaterialsJson("[{\"title\":\"几何原本\",\"kind\":\"book\",\"note\":\"经典\",\"url\":\"https://example.com\"}]");
        node.setTagsJson("[\"数学\",\"基础学科\"]");
        node.setPrerequisitesJson("[\"physics\"]");
        when(nodeRepository.findAllByOrderBySortOrderAsc()).thenReturn(List.of(node));

        CivTreeView view = service.tree();

        assertThat(view.eras()).singleElement().satisfies(eraView -> {
            assertThat(eraView.id()).isEqualTo("ancient");
            assertThat(eraView.name()).isEqualTo("原始时代");
            assertThat(eraView.startYear()).isEqualTo(-10000);
        });
        assertThat(view.domains()).singleElement().satisfies(domainView ->
                assertThat(domainView.name()).isEqualTo("基础科学"));
        assertThat(view.nodes()).singleElement().satisfies(nodeView -> {
            assertThat(nodeView.id()).isEqualTo("mathematics");
            assertThat(nodeView.yearValue()).isEqualTo(500);
            assertThat(nodeView.materials()).extracting(MaterialView::title).containsExactly("几何原本");
            assertThat(nodeView.materials()).extracting(MaterialView::kind).containsExactly("book");
            assertThat(nodeView.tags()).containsExactly("数学", "基础学科");
            assertThat(nodeView.prerequisiteIds()).containsExactly("physics");
        });
    }

    @Test
    void treeDegradesDirtyJsonToEmptyListsWithoutFailingWholeTree() {
        CivTechNode good = node("writing", "ancient", "fundamental", 400);
        good.setMaterialsJson("[]");
        good.setTagsJson("[]");
        good.setPrerequisitesJson("[]");

        CivTechNode dirty = node("wheel", "ancient", "fundamental", 300);
        dirty.setMaterialsJson("{broken");
        dirty.setTagsJson(null);
        dirty.setPrerequisitesJson("not-a-json-array");

        when(eraRepository.findAllByOrderBySortOrderAsc()).thenReturn(List.of());
        when(domainRepository.findAllByOrderBySortOrderAsc()).thenReturn(List.of());
        when(nodeRepository.findAllByOrderBySortOrderAsc()).thenReturn(List.of(good, dirty));

        CivTreeView view = service.tree();

        assertThat(view.nodes()).hasSize(2);
        assertThat(view.nodes()).filteredOn(node -> "wheel".equals(node.id())).singleElement()
                .satisfies(node -> {
                    assertThat(node.materials()).isEmpty();
                    assertThat(node.tags()).isEmpty();
                    assertThat(node.prerequisiteIds()).isEmpty();
                    assertThat(node.name()).isEqualTo("wheel");
                });
        assertThat(view.nodes()).filteredOn(node -> "writing".equals(node.id())).singleElement()
                .satisfies(node -> assertThat(node.materials()).isEmpty());
    }

    @Test
    void ensureSeedSkipsWhenEraTableAlreadyHasData() {
        when(eraRepository.count()).thenReturn(3L);

        service.ensureSeed();

        verify(seedWriter, never()).writeIfAbsent(anyString(), any());
    }

    @Test
    void ensureSeedWritesSeedFileWhenDatabaseIsEmpty() {
        when(eraRepository.count()).thenReturn(0L);

        service.ensureSeed();

        ArgumentCaptor<CivSeedData> seedCaptor = ArgumentCaptor.forClass(CivSeedData.class);
        verify(seedWriter).writeIfAbsent(eq("civ-tree-v3"), seedCaptor.capture());

        CivSeedData seed = seedCaptor.getValue();
        assertThat(seed.eras()).isNotEmpty();
        assertThat(seed.domains()).isNotEmpty();
        assertThat(seed.nodes()).isNotEmpty();
        // 节点学习资料与跨领域前置必须随种子传入 writer，否则空库首屏的详情全部缺失
        assertThat(seed.nodes()).allSatisfy(node -> assertThat(node.materials()).isNotEmpty());
        assertThat(seed.prerequisites()).isNotEmpty();
    }

    @Test
    void ensureSeedSwallowsConcurrentWriteConflict() {
        when(eraRepository.count()).thenReturn(0L);
        org.mockito.Mockito.doThrow(new DataIntegrityViolationException("duplicate seed version"))
                .when(seedWriter).writeIfAbsent(anyString(), any());

        // 其他实例已抢先灌库时应静默跳过，不能把启动流程拖垮
        assertThatCode(() -> service.ensureSeed()).doesNotThrowAnyException();
        verify(seedWriter).writeIfAbsent(anyString(), any());
    }

    private CivEra era(String id, String name, Integer startYear, Integer endYear) {
        CivEra era = new CivEra();
        era.setId(id);
        era.setName(name);
        era.setStartYear(startYear);
        era.setEndYear(endYear);
        era.setSummary("summary-" + id);
        era.setColor("#123456");
        era.setSortOrder(1);
        return era;
    }

    private CivDomain domain(String id, String name) {
        CivDomain domain = new CivDomain();
        domain.setId(id);
        domain.setName(name);
        domain.setDescription("description-" + id);
        domain.setColor("#654321");
        domain.setSortOrder(1);
        return domain;
    }

    private CivTechNode node(String id, String eraId, String domainId, Integer yearValue) {
        CivTechNode node = new CivTechNode();
        node.setId(id);
        node.setEraId(eraId);
        node.setDomainId(domainId);
        node.setName(id);
        node.setYearLabel(String.valueOf(yearValue));
        node.setYearValue(yearValue);
        node.setSummary("summary-" + id);
        node.setPrinciple("principle-" + id);
        node.setNecessity("necessity-" + id);
        node.setImpact("impact-" + id);
        node.setSortOrder(1);
        return node;
    }
}
