package com.typinggame.civ.dto;

import java.util.List;

/**
 * 技术节点展示模型：一次返回完整详情，避免前端点击时再发请求。
 */
public record TechNodeView(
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
        List<MaterialView> materials,
        List<String> tags,
        /** 跨领域前置技术与基础学科，parentId 之外的多对多依赖 */
        List<String> prerequisiteIds,
        Integer sortOrder
) {
}
