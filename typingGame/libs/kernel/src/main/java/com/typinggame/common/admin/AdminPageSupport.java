package com.typinggame.common.admin;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import org.springframework.data.domain.Page;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 管理端分页/概览响应拼装：出站一律转成普通 Map，避免把 JPA 实体塞进 ResultMessage。
 */
public class AdminPageSupport {

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .findAndRegisterModules()
            .disable(SerializationFeature.FAIL_ON_EMPTY_BEANS);
    private static final TypeReference<LinkedHashMap<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private AdminPageSupport() {
    }

    public static Map<String, Object> map(Object... kv) {
        Map<String, Object> map = new HashMap<>();
        for (int i = 0; i + 1 < kv.length; i += 2) {
            map.put(String.valueOf(kv[i]), kv[i + 1]);
        }
        return map;
    }

    /** 分页结果；items 中的实体会转成字段 Map。 */
    public static Map<String, Object> pageMap(String itemsKey, Page<?> page) {
        return pageMap(itemsKey, page, AdminPageSupport::toPlainMap);
    }

    public static <T> Map<String, Object> pageMap(String itemsKey, Page<T> page, Function<T, ?> mapper) {
        List<?> items = page.getContent().stream().map(mapper).toList();
        // 同步输出 page/pageSize，使管理端分页与 PageResponse 契约对齐；旧前端忽略新增字段即兼容
        return map(itemsKey, items,
                "total", page.getTotalElements(),
                "page", page.getNumber() + 1,
                "pageSize", page.getSize());
    }

    /** 实体 / DTO → 可 JSON 序列化的普通 Map（尊重 @JsonIgnore）。 */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> toPlainMap(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Map<?, ?> m) {
            return new LinkedHashMap<>((Map<String, Object>) m);
        }
        return MAPPER.convertValue(value, MAP_TYPE);
    }

    public static List<Map<String, Object>> toPlainMaps(List<?> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream().map(AdminPageSupport::toPlainMap).toList();
    }
}
