package com.typinggame.dict.controller;

import com.typinggame.dict.service.InternalAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 词库 internal admin 入口：分页/过滤参数透传与 Map 快照直接出站。
 */
class InternalAdminControllerTest {

    private final InternalAdminService internalAdminService = mock(InternalAdminService.class);
    private InternalAdminController controller;

    @BeforeEach
    void setUp() {
        controller = new InternalAdminController(internalAdminService);
    }

    @Test
    void systemDictionariesForwardAllFilters() {
        Map<String, Object> page = Map.of("items", List.of(), "total", 0);
        when(internalAdminService.getSystemDictionaries(1, 20, "基础", "日常", true)).thenReturn(page);

        assertEquals(page, controller.systemDictionaries(1, 20, "基础", "日常", true).getBody().getData());
    }

    @Test
    void customDictionariesForwardOwnerAndVisibility() {
        Map<String, Object> page = Map.of("items", List.of(), "total", 0);
        when(internalAdminService.getCustomDictionaries(2, 50, 7, "我的", false)).thenReturn(page);

        assertEquals(page, controller.customDictionaries(2, 50, 7, "我的", false).getBody().getData());
    }

    @Test
    void wordQueriesForwardDictIdAndPaging() {
        Map<String, Object> page = Map.of("items", List.of(), "total", 0);
        when(internalAdminService.getSystemDictionaryWords(3, 1, 50)).thenReturn(page);
        when(internalAdminService.getCustomDictionaryWords(4, 2, 10)).thenReturn(page);

        assertEquals(page, controller.systemWords(3, 1, 50).getBody().getData());
        assertEquals(page, controller.customWords(4, 2, 10).getBody().getData());
        verify(internalAdminService).getSystemDictionaryWords(3, 1, 50);
        verify(internalAdminService).getCustomDictionaryWords(4, 2, 10);
    }

    @Test
    void overviewReturnsCounts() {
        when(internalAdminService.getOverview()).thenReturn(Map.of("systemDictionaryCount", 3L));

        assertEquals(3L, controller.overview().getBody().getData().get("systemDictionaryCount"));
    }
}
