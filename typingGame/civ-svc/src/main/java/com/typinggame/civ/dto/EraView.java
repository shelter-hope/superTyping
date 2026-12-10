package com.typinggame.civ.dto;

/** 时代展示模型：前端按 sortOrder 竖直排列时间层。 */
public record EraView(
        String id,
        String name,
        Integer startYear,
        Integer endYear,
        String summary,
        String color,
        Integer sortOrder
) {
}
