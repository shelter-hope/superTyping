package com.typinggame.civ.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.civ.entity.CivDomain;
import com.typinggame.civ.entity.CivEra;
import com.typinggame.civ.entity.CivSeedMeta;
import com.typinggame.civ.entity.CivTechNode;
import com.typinggame.civ.repository.CivDomainRepository;
import com.typinggame.civ.repository.CivEraRepository;
import com.typinggame.civ.repository.CivSeedMetaRepository;
import com.typinggame.civ.repository.CivTechNodeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 种子写入器的并发与落库护栏：版本行必须比三表先写（唯一键冲突才能挡住并发实例），
 * 已存在的版本不得覆盖人工修订，节点 JSON 字段必须随实体一起落库。
 */
@ExtendWith(MockitoExtension.class)
class CivSeedWriterTest {

    @Mock
    private CivSeedMetaRepository seedMetaRepository;

    @Mock
    private CivEraRepository eraRepository;

    @Mock
    private CivDomainRepository domainRepository;

    @Mock
    private CivTechNodeRepository nodeRepository;

    private CivSeedWriter writer;

    @BeforeEach
    void setUp() {
        writer = new CivSeedWriter(seedMetaRepository, eraRepository, domainRepository, nodeRepository,
                new ObjectMapper());
    }

    @Test
    void skipsWhenVersionAlreadyRecorded() {
        when(seedMetaRepository.existsById("civ-tree-v3")).thenReturn(true);

        writer.writeIfAbsent("civ-tree-v3", sampleSeed());

        verify(seedMetaRepository, never()).saveAndFlush(any());
        verifyNoInteractions(eraRepository, domainRepository, nodeRepository);
    }

    @Test
    @SuppressWarnings("unchecked")
    void recordsVersionBeforeWritingThreeTables() {
        when(seedMetaRepository.existsById("civ-tree-v3")).thenReturn(false);

        writer.writeIfAbsent("civ-tree-v3", sampleSeed());

        // 版本行必须先落库并 flush，唯一键冲突才能让并发实例在写三表前失败
        InOrder inOrder = inOrder(seedMetaRepository, eraRepository, domainRepository, nodeRepository);
        ArgumentCaptor<CivSeedMeta> metaCaptor = ArgumentCaptor.forClass(CivSeedMeta.class);
        inOrder.verify(seedMetaRepository).saveAndFlush(metaCaptor.capture());
        assertThat(metaCaptor.getValue().getSeedVersion()).isEqualTo("civ-tree-v3");
        assertThat(metaCaptor.getValue().getAppliedAt()).isNotNull();

        ArgumentCaptor<List<CivEra>> eras = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<CivDomain>> domains = ArgumentCaptor.forClass(List.class);
        ArgumentCaptor<List<CivTechNode>> nodes = ArgumentCaptor.forClass(List.class);
        inOrder.verify(eraRepository).saveAll(eras.capture());
        inOrder.verify(domainRepository).saveAll(domains.capture());
        inOrder.verify(nodeRepository).saveAll(nodes.capture());

        assertThat(eras.getValue()).singleElement().satisfies(era -> {
            assertThat(era.getId()).isEqualTo("ancient");
            assertThat(era.getName()).isEqualTo("古典文明");
        });
        assertThat(domains.getValue()).singleElement()
                .satisfies(domain -> assertThat(domain.getId()).isEqualTo("fundamental"));
        assertThat(nodes.getValue()).singleElement().satisfies(node -> {
            assertThat(node.getId()).isEqualTo("mathematics");
            assertThat(node.getMaterialsJson()).contains("\"title\":\"几何原本\"");
            assertThat(node.getTagsJson()).contains("数学");
            assertThat(node.getPrerequisitesJson()).contains("physics");
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    void treatsMissingPrerequisitesAndNullJsonFieldsAsEmptyLists() {
        when(seedMetaRepository.existsById("civ-tree-v4")).thenReturn(false);
        CivSeedData.EraSeed era = new CivSeedData.EraSeed(
                "ancient", "古典文明", -3000, 500, "summary", "#a8743a", 1);
        CivSeedData.DomainSeed domain = new CivSeedData.DomainSeed(
                "fundamental", "基础科学", "description", "#4fb8a6", 1);
        CivSeedData.NodeSeed node = new CivSeedData.NodeSeed(
                "mathematics", "ancient", "fundamental", null, "数学", "约公元前 3000 年", -3000,
                "summary", "principle", "necessity", "impact", null, null, 1);
        CivSeedData seed = new CivSeedData("civ-tree-v4", List.of(era), List.of(domain), List.of(node), null);

        writer.writeIfAbsent("civ-tree-v4", seed);

        ArgumentCaptor<List<CivTechNode>> nodes = ArgumentCaptor.forClass(List.class);
        verify(nodeRepository).saveAll(nodes.capture());
        CivTechNode saved = nodes.getValue().get(0);
        assertThat(saved.getMaterialsJson()).isEqualTo("[]");
        assertThat(saved.getTagsJson()).isEqualTo("[]");
        assertThat(saved.getPrerequisitesJson()).isEqualTo("[]");
    }

    @Test
    void wrapsJsonSerializationFailure() {
        ObjectMapper brokenMapper = mock(ObjectMapper.class);
        try {
            when(brokenMapper.writeValueAsString(any()))
                    .thenThrow(new com.fasterxml.jackson.core.JsonProcessingException("cannot serialize") {
                    });
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new AssertionError("mock 配置不应抛出受检异常", ex);
        }
        CivSeedWriter brokenWriter = new CivSeedWriter(seedMetaRepository, eraRepository, domainRepository,
                nodeRepository, brokenMapper);
        when(seedMetaRepository.existsById("civ-tree-v5")).thenReturn(false);

        assertThatThrownBy(() -> brokenWriter.writeIfAbsent("civ-tree-v5", sampleSeed()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("文明树节点 JSON 序列化失败");
    }

    private CivSeedData sampleSeed() {
        CivSeedData.EraSeed era = new CivSeedData.EraSeed(
                "ancient", "古典文明", -3000, 500, "summary", "#a8743a", 1);
        CivSeedData.DomainSeed domain = new CivSeedData.DomainSeed(
                "fundamental", "基础科学", "description", "#4fb8a6", 1);
        CivSeedData.NodeSeed node = new CivSeedData.NodeSeed(
                "mathematics", "ancient", "fundamental", null, "数学", "约公元前 3000 年", -3000,
                "summary", "principle", "necessity", "impact",
                List.of(new CivSeedData.MaterialSeed("几何原本", "book", "经典", "")),
                List.of("数学"), 1);
        return new CivSeedData("civ-tree-v3", List.of(era), List.of(domain), List.of(node),
                Map.of("mathematics", List.of("physics")));
    }
}
