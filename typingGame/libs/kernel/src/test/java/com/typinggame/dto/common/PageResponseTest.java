package com.typinggame.dto.common;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 统一分页契约单测：页码 1 基转换、总数与页大小透传、元素映射。
 */
class PageResponseTest {

    @Test
    void convertsSpringDataPageToPublicContract() {
        PageImpl<String> source = new PageImpl<>(List.of("a", "b"), PageRequest.of(1, 2), 5);

        PageResponse<String> response = PageResponse.of(source);

        assertEquals(List.of("a", "b"), response.getItems());
        assertEquals(5, response.getTotal());
        assertEquals(2, response.getPage());
        assertEquals(2, response.getPageSize());
    }

    @Test
    void mapsPageElementsWhileKeepingPagingMetadata() {
        PageImpl<String> source = new PageImpl<>(List.of("abc", "de"), PageRequest.of(0, 10), 2);

        PageResponse<Integer> response = PageResponse.of(source, String::length);

        assertEquals(List.of(3, 2), response.getItems());
        assertEquals(2, response.getTotal());
        assertEquals(1, response.getPage());
        assertEquals(10, response.getPageSize());
    }

    @Test
    void buildsFromExplicitValuesForNonJpaSources() {
        PageResponse<String> response = PageResponse.of(List.of("x"), 1, 3, 20);

        assertEquals(List.of("x"), response.getItems());
        assertEquals(1, response.getTotal());
        assertEquals(3, response.getPage());
        assertEquals(20, response.getPageSize());
    }
}
