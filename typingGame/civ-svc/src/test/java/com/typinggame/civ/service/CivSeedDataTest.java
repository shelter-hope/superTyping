package com.typinggame.civ.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 种子文件是文明树全部内容的唯一来源，本测试守护其可解析性与引用完整性：
 * 字段名与 CivSeedData 不一致、父子/时代/领域引用断裂或详情缺失，都会让线上出现空详情。
 */
class CivSeedDataTest {

    private static CivSeedData seed;

    @BeforeAll
    static void loadSeed() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        try (InputStream input = new ClassPathResource("seed/civ-tree.json").getInputStream()) {
            seed = mapper.readValue(input, CivSeedData.class);
        }
    }

    @Test
    void 覆盖原始时代到未来时代且节点数量充足() {
        assertThat(seed.eras()).hasSize(10);
        assertThat(seed.domains()).hasSize(8);
        assertThat(seed.nodes()).hasSizeGreaterThanOrEqualTo(190);

        assertThat(seed.eras()).extracting(CivSeedData.EraSeed::name)
                .contains("原始时代", "农业时代", "古典文明", "中世纪", "大航海与科学革命",
                        "工业时代", "电气时代", "信息时代", "智能时代", "星际时代");
        assertThat(seed.eras()).extracting(CivSeedData.EraSeed::startYear)
                .isSorted();

        // 时间轴是文明树的主骨架，任一时代空缺都会让场景出现断层
        assertThat(seed.eras()).allSatisfy(era ->
                assertThat(seed.nodes()).anyMatch(node -> era.id().equals(node.eraId())));
    }

    @Test
    void 每个节点都有原理与学习资料() {
        assertThat(seed.nodes()).allSatisfy(node -> {
            assertThat(node.name()).isNotBlank();
            assertThat(node.summary()).isNotBlank();
            assertThat(node.principle()).isNotBlank();
            assertThat(node.necessity()).isNotBlank();
            assertThat(node.impact()).isNotBlank();
            assertThat(node.materials()).isNotEmpty();
            assertThat(node.materials()).allSatisfy(material -> assertThat(material.title()).isNotBlank());
        });
    }

    @Test
    void 时代与领域引用完整且父子关系可解析() {
        Set<String> eraIds = seed.eras().stream().map(CivSeedData.EraSeed::id).collect(Collectors.toSet());
        Set<String> domainIds = seed.domains().stream().map(CivSeedData.DomainSeed::id).collect(Collectors.toSet());
        Set<String> nodeIds = seed.nodes().stream().map(CivSeedData.NodeSeed::id).collect(Collectors.toSet());

        assertThat(nodeIds).hasSize(seed.nodes().size());
        assertThat(seed.nodes()).allSatisfy(node -> {
            assertThat(eraIds).contains(node.eraId());
            assertThat(domainIds).contains(node.domainId());
            if (node.parentId() != null) {
                assertThat(nodeIds).contains(node.parentId());
                assertThat(node.parentId()).isNotEqualTo(node.id());
            }
        });
    }

    @Test
    void 前置技术必须早于后续技术且链路无环() {
        Map<String, CivSeedData.NodeSeed> byId = seed.nodes().stream()
                .collect(Collectors.toMap(CivSeedData.NodeSeed::id, node -> node));

        seed.nodes().forEach(node -> {
            // 前置技术晚于当前技术会破坏文明树的时间因果
            if (node.parentId() != null) {
                assertThat(byId.get(node.parentId()).yearValue())
                        .as("节点 %s 的前置 %s 年份必须不晚于自身", node.id(), node.parentId())
                        .isLessThanOrEqualTo(node.yearValue());
            }
            // 单父链最多回溯全部节点，超过则说明存在环
            Set<String> visited = new HashSet<>();
            String cursor = node.parentId();
            while (cursor != null) {
                assertThat(visited.add(cursor))
                        .as("节点 %s 的前置链存在环", node.id())
                        .isTrue();
                assertThat(visited).hasSizeLessThanOrEqualTo(seed.nodes().size());
                cursor = byId.get(cursor).parentId();
            }
        });
    }

    @Test
    void 基础科学领域承载数学物理化学等基础学科() {
        CivSeedData.DomainSeed fundamental = seed.domains().stream()
                .filter(domain -> "fundamental".equals(domain.id()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("缺少基础科学领域 fundamental"));

        assertThat(fundamental.name()).isEqualTo("基础科学");
        Map<String, CivSeedData.NodeSeed> byId = seed.nodes().stream()
                .collect(Collectors.toMap(CivSeedData.NodeSeed::id, node -> node));

        // 一切应用技术都应建立在这些基础学科之上，任一缺失都会让「学科复合」失去地基
        assertThat(byId).containsKeys("mathematics", "physics", "chemistry", "biology",
                "engineering", "computer_science");
        List.of("mathematics", "physics", "chemistry", "biology", "engineering", "computer_science")
                .forEach(id -> assertThat(byId.get(id).domainId())
                        .as("基础学科 %s 必须归属 fundamental", id)
                        .isEqualTo("fundamental"));
    }

    @Test
    void 前置技术引用完整且体现跨领域学科复合() {
        Set<String> nodeIds = seed.nodes().stream().map(CivSeedData.NodeSeed::id).collect(Collectors.toSet());
        Map<String, CivSeedData.NodeSeed> byId = seed.nodes().stream()
                .collect(Collectors.toMap(CivSeedData.NodeSeed::id, node -> node));
        Map<String, List<String>> prerequisites = seed.prerequisites();

        assertThat(prerequisites).isNotEmpty();
        // 所有前置 id 必须可解析，否则前端会画出指向空节点的悬空连线
        prerequisites.forEach((nodeId, prerequisiteIds) -> {
            assertThat(nodeIds).as("前置映射的 key 必须是真实节点：%s", nodeId).contains(nodeId);
            for (String prerequisiteId : prerequisiteIds) {
                assertThat(nodeIds).as("节点 %s 的前置 %s 不存在", nodeId, prerequisiteId).contains(prerequisiteId);
                assertThat(prerequisiteId).as("节点 %s 不允许自引用前置", nodeId).isNotEqualTo(nodeId);
                assertThat(byId.get(prerequisiteId).yearValue())
                        .as("节点 %s 的前置 %s 年份必须不晚于自身", nodeId, prerequisiteId)
                        .isLessThanOrEqualTo(byId.get(nodeId).yearValue());
            }
        });

        // 跨领域前置是「学科复合」的证据，数量过少说明领域仍然孤立
        long crossDomainLinks = prerequisites.entrySet().stream()
                .flatMap(entry -> entry.getValue().stream()
                        .map(prerequisiteId -> Map.entry(byId.get(entry.getKey()).domainId(),
                                byId.get(prerequisiteId).domainId())))
                .filter(pair -> !pair.getKey().equals(pair.getValue()))
                .count();
        assertThat(crossDomainLinks).isGreaterThanOrEqualTo(100);
    }

    @Test
    void 未来时代存在必然出现的技术节点() {
        List<CivSeedData.NodeSeed> future = seed.nodes().stream()
                .filter(node -> "intelligent".equals(node.eraId()) || "interstellar".equals(node.eraId()))
                .toList();
        assertThat(future).isNotEmpty();
        assertThat(future).allSatisfy(node -> assertThat(node.necessity()).isNotBlank());
    }
}
