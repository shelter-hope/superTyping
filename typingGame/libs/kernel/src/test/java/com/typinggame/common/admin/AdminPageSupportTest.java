package com.typinggame.common.admin;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 管理端响应拼装契约：分页字段与 PageResponse 对齐、实体转普通 Map、
 * null 集合降级为空列表，避免把 JPA 实体直接出站。
 */
class AdminPageSupportTest {

    @Test
    void mapPairsKeysAndValuesAndIgnoresDanglingKey() {
        Map<String, Object> map = AdminPageSupport.map("a", 1, "b", 2, "dangling");

        assertThat(map).containsEntry("a", 1).containsEntry("b", 2).hasSize(2);
    }

    @Test
    void pageMapUsesProvidedMapperAndPageMetadata() {
        Page<String> page = new PageImpl<>(List.of("a", "b"), PageRequest.of(1, 10), 25);

        Map<String, Object> result = AdminPageSupport.pageMap("items", page, String::toUpperCase);

        assertThat(result.get("items")).isEqualTo(List.of("A", "B"));
        assertThat(result.get("total")).isEqualTo(25L);
        assertThat(result.get("page")).isEqualTo(2);
        assertThat(result.get("pageSize")).isEqualTo(10);
    }

    @Test
    @SuppressWarnings("unchecked")
    void defaultPageMapConvertsPageContentToPlainMaps() {
        Page<Map<String, Object>> page = new PageImpl<>(List.of(Map.of("id", 1)));

        Map<String, Object> result = AdminPageSupport.pageMap("items", page);

        List<Map<String, Object>> items = (List<Map<String, Object>>) result.get("items");
        assertThat(items).hasSize(1);
        assertThat(items.get(0)).containsEntry("id", 1);
    }

    @Test
    void toPlainMapHandlesNullMapAndPojo() {
        assertThat(AdminPageSupport.toPlainMap(null)).isNull();
        assertThat(AdminPageSupport.toPlainMap(Map.of("id", 1))).containsEntry("id", 1);
        assertThat(AdminPageSupport.toPlainMap(new Sample())).containsEntry("value", 3);
    }

    @Test
    void toPlainMapsHandlesNullCollectionAndNullElements() {
        assertThat(AdminPageSupport.toPlainMaps(null)).isEmpty();

        List<Map<String, Object>> converted = AdminPageSupport.toPlainMaps(
                Arrays.asList(Map.of("id", 1), null));
        assertThat(converted).hasSize(2);
        assertThat(converted.get(0)).containsEntry("id", 1);
        assertThat(converted.get(1)).isNull();
    }

    public static class Sample {
        public int getValue() {
            return 3;
        }
    }
}
