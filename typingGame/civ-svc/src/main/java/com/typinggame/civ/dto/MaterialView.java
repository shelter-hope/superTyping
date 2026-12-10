package com.typinggame.civ.dto;

/** 学习资料：kind 取值 book / course / paper / video / doc，供前端展示不同徽标。 */
public record MaterialView(
        String title,
        String kind,
        String note,
        String url
) {
}
