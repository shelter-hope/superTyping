package com.typinggame.dict.controller;

import com.typinggame.dict.dto.SystemDictionaryView;
import com.typinggame.dict.entity.SystemDictionary;
import com.typinggame.dict.service.DictionaryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 开放读接口：只暴露系统词库元数据并映射为公开视图，不涉及用户词库。
 */
class OpenDictionaryControllerTest {

    private final DictionaryService dictionaryService = mock(DictionaryService.class);
    private OpenDictionaryController controller;

    @BeforeEach
    void setUp() {
        controller = new OpenDictionaryController(dictionaryService);
    }

    @Test
    void mapsSystemDictionariesToPublicView() {
        SystemDictionary dict = new SystemDictionary(1, "基础词库", "描述", 100, "日常", true,
                "/files/base.txt", "base.txt", new Date(0), new Date(1000));
        when(dictionaryService.getSystemDictionaries()).thenReturn(List.of(dict));

        List<SystemDictionaryView> views = controller.listSystemDictionaries().getBody().getData();

        assertEquals(1, views.size());
        assertEquals(1, views.get(0).dictId());
        assertEquals("基础词库", views.get(0).name());
        assertEquals(100, views.get(0).wordCount());
        assertTrue(views.get(0).isActive());
        assertEquals("base.txt", views.get(0).fileName());
    }

    @Test
    void emptyCatalogReturnsEmptyList() {
        when(dictionaryService.getSystemDictionaries()).thenReturn(List.of());

        assertTrue(controller.listSystemDictionaries().getBody().getData().isEmpty());
    }
}
