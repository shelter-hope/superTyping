package com.typinggame.dict.controller;

import com.typinggame.dict.entity.CustomDictionary;
import com.typinggame.dict.entity.SystemDictionary;
import com.typinggame.dict.entity.SystemDictionaryWord;
import com.typinggame.dict.service.DictionaryAdminService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 词库管理 API：系统词库增删改/启停/导入导出、词条维护、自定义词库可见性，
 * 布尔入参兼容 true 与 "true" 两种前端传法。
 */
class DictionaryAdminControllerTest {

    private DictionaryAdminService adminService;
    private DictionaryAdminController controller;

    @BeforeEach
    void setUp() {
        adminService = mock(DictionaryAdminService.class);
        controller = new DictionaryAdminController(adminService);
    }

    @Test
    void systemDictionaryCrudDelegates() {
        SystemDictionary entity = new SystemDictionary();
        entity.setDictId(1);
        when(adminService.createSystemDictionary(anyMap())).thenReturn(entity);
        when(adminService.updateSystemDictionary(eq(1), anyMap())).thenReturn(entity);
        when(adminService.setSystemDictionaryActive(1, true)).thenReturn(entity);

        assertEquals(1, controller.create(Map.of("name", "basic")).getBody().getData().dictId());
        assertEquals(1, controller.update(1, Map.of("name", "basic")).getBody().getData().dictId());
        assertEquals(1, controller.active(1, Map.of("isActive", "true")).getBody().getData().dictId());
        verify(adminService).setSystemDictionaryActive(1, true);

        controller.delete(1);
        verify(adminService).deleteSystemDictionary(1);

        when(adminService.importSystemDictionary(anyMap())).thenReturn(Map.of("created", 3));
        assertEquals(3, controller.importDictionary(Map.of("content", "a\nb")).getBody().getData().get("created"));

        when(adminService.exportWords(1)).thenReturn("a,b");
        assertEquals("dictionary-1.csv", controller.export(1).getBody().getData().get("filename"));
        assertEquals("a,b", controller.export(1).getBody().getData().get("content"));
    }

    @Test
    void activeTreatsFalsyAsInactive() {
        SystemDictionary entity = new SystemDictionary();
        when(adminService.setSystemDictionaryActive(1, false)).thenReturn(entity);

        controller.active(1, Map.of("isActive", false));
        verify(adminService).setSystemDictionaryActive(1, false);
    }

    @Test
    void wordCrudDelegates() {
        SystemDictionaryWord word = new SystemDictionaryWord();
        word.setWordId(9);
        when(adminService.createWord(anyMap())).thenReturn(word);
        when(adminService.updateWord(eq(9), anyMap())).thenReturn(word);

        assertEquals(9, controller.createWord(Map.of("word", "hi")).getBody().getData().wordId());
        assertEquals(9, controller.updateWord(9, Map.of("word", "hi")).getBody().getData().wordId());

        controller.deleteWord(9);
        verify(adminService).deleteWord(9);
    }

    @Test
    void visibilityAcceptsBooleanAndString() {
        CustomDictionary entity = new CustomDictionary();
        entity.setDictId(2);
        when(adminService.setCustomVisibility(2, true)).thenReturn(entity);
        when(adminService.setCustomVisibility(2, false)).thenReturn(entity);

        assertEquals(2, controller.visibility(2, Map.of("isPublic", true)).getBody().getData().dictId());
        assertEquals(2, controller.visibility(2, Map.of("isPublic", "false")).getBody().getData().dictId());
        verify(adminService).setCustomVisibility(2, true);
        verify(adminService).setCustomVisibility(2, false);
    }

    private static Map<String, Object> anyMap() {
        return org.mockito.ArgumentMatchers.any();
    }
}
