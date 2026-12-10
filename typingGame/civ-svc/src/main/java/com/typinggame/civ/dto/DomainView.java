package com.typinggame.civ.dto;

/** 技术领域展示模型：前端按 sortOrder 计算分支角度。 */
public record DomainView(
        String id,
        String name,
        String description,
        String color,
        Integer sortOrder
) {
}
