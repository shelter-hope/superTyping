package com.typinggame.dict.controller;

import com.typinggame.dict.service.InternalDictionaryService;
import com.typinggame.dto.dictionary.DictionaryIdsQueryDTO;
import com.typinggame.dto.dictionary.DictionaryPracticeUpdateDTO;
import com.typinggame.dto.dictionary.DictionaryWordsQueryDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * 词库内部接口：SYSTEM/CUSTOM 来源路由、词条去重与练习回写结果结构。
 */
class InternalDictionaryControllerTest {

    private final InternalDictionaryService internalDictionaryService = mock(InternalDictionaryService.class);
    private InternalDictionaryController controller;

    @BeforeEach
    void setUp() {
        controller = new InternalDictionaryController(internalDictionaryService);
    }

    @Test
    void idsRoutesSystemSourceIgnoringCase() {
        DictionaryIdsQueryDTO query = new DictionaryIdsQueryDTO();
        query.setSource("system");
        query.setDictIds(List.of(1, 2));
        when(internalDictionaryService.activeSystemDictIds(List.of(1, 2))).thenReturn(List.of(1));

        assertEquals(List.of(1), controller.ids(query));
        verify(internalDictionaryService).activeSystemDictIds(List.of(1, 2));
        verifyNoMoreInteractions(internalDictionaryService);
    }

    @Test
    void idsRoutesCustomSourceWithOwnerCheck() {
        DictionaryIdsQueryDTO query = new DictionaryIdsQueryDTO();
        query.setSource("CUSTOM");
        query.setDictIds(List.of(3));
        query.setUserId(7);
        when(internalDictionaryService.allowedCustomDictIds(List.of(3), 7)).thenReturn(List.of(3));

        assertEquals(List.of(3), controller.ids(query));
        verify(internalDictionaryService).allowedCustomDictIds(List.of(3), 7);
    }

    @Test
    @SuppressWarnings("unchecked")
    void wordsDeduplicatesRequestedWords() {
        DictionaryWordsQueryDTO query = new DictionaryWordsQueryDTO();
        query.setSource("CUSTOM");
        query.setDictIds(List.of(3));
        query.setWords(List.of("a", "a", " b ", "b"));
        query.setLimit(10);
        when(internalDictionaryService.words(eq("CUSTOM"), eq(List.of(3)), any(), eq(10))).thenReturn(List.of());

        controller.words(query);

        ArgumentCaptor<Collection<String>> words = ArgumentCaptor.forClass(Collection.class);
        verify(internalDictionaryService).words(eq("CUSTOM"), eq(List.of(3)), words.capture(), eq(10));
        assertEquals(new LinkedHashSet<>(List.of("a", " b ", "b")), words.getValue());
    }

    @Test
    void wordsWithoutFilterStayNull() {
        DictionaryWordsQueryDTO query = new DictionaryWordsQueryDTO();
        query.setSource("SYSTEM");
        query.setDictIds(List.of(1));
        query.setLimit(50);

        controller.words(query);

        verify(internalDictionaryService).words("SYSTEM", List.of(1), null, 50);
    }

    @Test
    void practiceReturnsUpdatedCount() {
        DictionaryPracticeUpdateDTO update = new DictionaryPracticeUpdateDTO();
        update.setDictIds(List.of(3));
        when(internalDictionaryService.updatePractice(update)).thenReturn(3);

        Map<String, Object> result = controller.practice(update);

        assertEquals(3, result.get("updated"));
        verify(internalDictionaryService).updatePractice(update);
    }
}
