package com.typinggame.civ.service;

import java.util.List;
import java.util.Map;

/**
 * 种子文件（classpath:seed/civ-tree.json）的映射结构。
 * 独立于 HTTP DTO，避免为灌库方便而污染对外契约。
 *
 * prerequisites 以「节点 id → 前置技术/基础学科 id 列表」表达多对多依赖：
 * parentId 只保留一条主干链用于布局，前置列表则体现跨领域复合与学科基础关系。
 */
public record CivSeedData(
        /* 种子版本：写入 civ_seed_meta，多实例/重复启动据此判定是否已灌；缺省视为 unversioned。 */
        String version,
        List<EraSeed> eras,
        List<DomainSeed> domains,
        List<NodeSeed> nodes,
        Map<String, List<String>> prerequisites
) {
    public record EraSeed(
            String id,
            String name,
            Integer startYear,
            Integer endYear,
            String summary,
            String color,
            Integer sortOrder
    ) {
    }

    public record DomainSeed(
            String id,
            String name,
            String description,
            String color,
            Integer sortOrder
    ) {
    }

    public record NodeSeed(
            String id,
            String eraId,
            String domainId,
            String parentId,
            String name,
            String yearLabel,
            Integer yearValue,
            String summary,
            String principle,
            String necessity,
            String impact,
            List<MaterialSeed> materials,
            List<String> tags,
            Integer sortOrder
    ) {
    }

    public record MaterialSeed(
            String title,
            String kind,
            String note,
            String url
    ) {
    }
}
