package com.typinggame.dict.service.impl;

import com.typinggame.dict.repository.CustomDictionaryRepository;
import com.typinggame.dict.repository.DictionaryWordRepository;
import com.typinggame.dict.repository.SystemDictionaryRepository;
import com.typinggame.dict.repository.SystemDictionaryWordRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 词库管理查询：分页收敛（page≥1、size≤200）、词库列表按主键倒序、词条按默认序。
 */
class InternalAdminServiceImplTest {

    private final SystemDictionaryRepository systemDictionaryRepository = mock(SystemDictionaryRepository.class);
    private final CustomDictionaryRepository customDictionaryRepository = mock(CustomDictionaryRepository.class);
    private final SystemDictionaryWordRepository systemDictionaryWordRepository = mock(SystemDictionaryWordRepository.class);
    private final DictionaryWordRepository dictionaryWordRepository = mock(DictionaryWordRepository.class);
    private InternalAdminServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new InternalAdminServiceImpl(systemDictionaryRepository, customDictionaryRepository,
                systemDictionaryWordRepository, dictionaryWordRepository);
    }

    @Test
    void systemDictionariesClampPagingAndSortByDictIdDesc() {
        PageRequest expected = PageRequest.of(0, 200, Sort.by(Sort.Direction.DESC, "dictId"));
        when(systemDictionaryRepository.findAll(any(Specification.class), eq(expected))).thenReturn(Page.empty());

        Map<String, Object> result = service.getSystemDictionaries(0, 500, "基础", "日常", true);

        assertTrue(result.containsKey("items"));
        verify(systemDictionaryRepository).findAll(any(Specification.class), eq(expected));
    }

    @Test
    void customDictionariesForwardOwnerFilter() {
        PageRequest expected = PageRequest.of(1, 20, Sort.by(Sort.Direction.DESC, "dictId"));
        when(customDictionaryRepository.findAll(any(Specification.class), eq(expected))).thenReturn(Page.empty());

        Map<String, Object> result = service.getCustomDictionaries(2, 20, 7, null, false);

        assertTrue(result.containsKey("items"));
        verify(customDictionaryRepository).findAll(any(Specification.class), eq(expected));
    }

    @Test
    void wordQueriesUseDefaultPaging() {
        PageRequest expected = PageRequest.of(0, 50);
        Page<com.typinggame.dict.entity.SystemDictionaryWord> systemPage = Page.empty();
        Page<com.typinggame.dict.entity.DictionaryWord> customPage = Page.empty();
        when(systemDictionaryWordRepository.findByDictId(eq(3), any(Pageable.class))).thenReturn(systemPage);
        when(dictionaryWordRepository.findByDictId(eq(4), any(Pageable.class))).thenReturn(customPage);

        assertTrue(service.getSystemDictionaryWords(3, 1, 50).containsKey("items"));
        assertTrue(service.getCustomDictionaryWords(4, 1, 50).containsKey("items"));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(systemDictionaryWordRepository).findByDictId(eq(3), pageable.capture());
        assertEquals(expected, pageable.getValue());
    }

    @Test
    void overviewReturnsCounts() {
        when(systemDictionaryRepository.count()).thenReturn(3L);
        when(customDictionaryRepository.count()).thenReturn(5L);

        Map<String, Object> overview = service.getOverview();

        assertEquals(3L, overview.get("systemDictionaryCount"));
        assertEquals(5L, overview.get("customDictionaryCount"));
    }
}
