package com.typinggame.civ.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.civ.dto.CivTreeView;
import com.typinggame.civ.entity.CivDomain;
import com.typinggame.civ.entity.CivEra;
import com.typinggame.civ.entity.CivTechNode;
import com.typinggame.civ.repository.CivDomainRepository;
import com.typinggame.civ.repository.CivEraRepository;
import com.typinggame.civ.repository.CivTechNodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 文明树服务护栏：快照映射对脏 JSON 单字段降级，种子编排区分「已有数据跳过 / 并发冲突跳过 / 读取失败显式报错」。
 */
class CivTreeServiceTest {

    private CivEraRepository eraRepository;
    private CivDomainRepository domainRepository;
    private CivTechNodeRepository nodeRepository;
    private CivSeedWriter seedWriter;

    @BeforeEach
    void setUp() {
        eraRepository = mock(CivEraRepository.class);
        domainRepository = mock(CivDomainRepository.class);
        nodeRepository = mock(CivTechNodeRepository.class);
        seedWriter = mock(CivSeedWriter.class);
    }

    @Test
    void mapsSnapshotAndDegradesBrokenJsonPerField() {
        CivEra era = new CivEra();
        era.setId("ancient");
        era.setName("古典文明");
        era.setStartYear(-3000);
        era.setEndYear(500);
        era.setSummary("summary");
        era.setColor("#a8743a");
        era.setSortOrder(1);
        CivDomain domain = new CivDomain();
        domain.setId("fundamental");
        domain.setName("基础科学");
        domain.setDescription("description");
        domain.setColor("#4fb8a6");
        domain.setSortOrder(1);
        CivTechNode node = new CivTechNode();
        node.setId("mathematics");
        node.setEraId("ancient");
        node.setDomainId("fundamental");
        node.setName("数学");
        node.setYearLabel("约公元前 3000 年");
        node.setYearValue(-3000);
        node.setSummary("summary");
        node.setPrinciple("principle");
        node.setNecessity("necessity");
        node.setImpact("impact");
        node.setMaterialsJson(null);
        node.setTagsJson("[\"数学\"]");
        node.setPrerequisitesJson("{broken");
        node.setSortOrder(1);
        when(eraRepository.findAllByOrderBySortOrderAsc()).thenReturn(List.of(era));
        when(domainRepository.findAllByOrderBySortOrderAsc()).thenReturn(List.of(domain));
        when(nodeRepository.findAllByOrderBySortOrderAsc()).thenReturn(List.of(node));

        CivTreeView view = new CivTreeService(eraRepository, domainRepository, nodeRepository, seedWriter,
                new ObjectMapper()).tree();

        assertThat(view.eras()).singleElement().satisfies(item -> assertThat(item.name()).isEqualTo("古典文明"));
        assertThat(view.domains()).singleElement().satisfies(item -> assertThat(item.id()).isEqualTo("fundamental"));
        assertThat(view.nodes()).singleElement().satisfies(item -> {
            assertThat(item.materials()).isEmpty();
            assertThat(item.tags()).containsExactly("数学");
            assertThat(item.prerequisiteIds()).isEmpty();
        });
    }

    @Test
    void ensureSeedSkipsWhenDataAlreadyPresent() {
        when(eraRepository.count()).thenReturn(2L);

        new CivTreeService(eraRepository, domainRepository, nodeRepository, seedWriter, new ObjectMapper()).ensureSeed();

        verifyNoInteractions(seedWriter);
    }

    @Test
    void ensureSeedNormalizesMissingVersionToUnversioned() throws IOException {
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        CivSeedData seed = new CivSeedData("  ", List.of(), List.of(), List.of(), null);
        when(objectMapper.readValue(any(InputStream.class), eq(CivSeedData.class))).thenReturn(seed);
        when(eraRepository.count()).thenReturn(0L);

        new CivTreeService(eraRepository, domainRepository, nodeRepository, seedWriter, objectMapper).ensureSeed();

        verify(seedWriter).writeIfAbsent("unversioned", seed);
    }

    @Test
    void ensureSeedSwallowsConcurrentVersionConflict() {
        when(eraRepository.count()).thenReturn(0L);
        doThrow(new DataIntegrityViolationException("duplicate version"))
                .when(seedWriter).writeIfAbsent(anyString(), any(CivSeedData.class));

        CivTreeService service = new CivTreeService(eraRepository, domainRepository, nodeRepository, seedWriter,
                new ObjectMapper());

        assertDoesNotThrow(service::ensureSeed);
    }

    @Test
    void ensureSeedWrapsSeedReadFailure() throws IOException {
        ObjectMapper objectMapper = mock(ObjectMapper.class);
        when(objectMapper.readValue(any(InputStream.class), eq(CivSeedData.class)))
                .thenThrow(new IOException("seed missing"));
        when(eraRepository.count()).thenReturn(0L);

        CivTreeService service = new CivTreeService(eraRepository, domainRepository, nodeRepository, seedWriter,
                objectMapper);

        assertThatThrownBy(service::ensureSeed)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("读取文明树种子文件失败");
        verifyNoInteractions(seedWriter);
    }
}
