package com.typinggame.dict.support;

import com.typinggame.dict.dto.CustomDictionaryView;
import com.typinggame.dict.dto.SystemDictionaryView;
import com.typinggame.dict.dto.SystemDictionaryWordView;
import com.typinggame.dict.entity.CustomDictionary;
import com.typinggame.dict.entity.SystemDictionary;
import com.typinggame.dict.entity.SystemDictionaryWord;
import org.junit.jupiter.api.Test;

import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 词库实体到对外视图的字段映射（含 null 容错），确保 API 不直接暴露 JPA 实体。
 */
class DictionaryViewMapperTest {

    @Test
    void mapsSystemDictionaryFields() {
        SystemDictionary entity = new SystemDictionary();
        entity.setDictId(1);
        entity.setName("basic");
        entity.setDescription("基础词库");
        entity.setWordCount(100);
        entity.setCategory("en");
        entity.setIsActive(true);
        entity.setFileUrl("/files/basic.json");
        entity.setFileName("basic.json");
        Date now = new Date();
        entity.setCreateTime(now);
        entity.setUpdateTime(now);

        SystemDictionaryView view = DictionaryViewMapper.toSystemView(entity);

        assertEquals(1, view.dictId());
        assertEquals("basic", view.name());
        assertEquals(100, view.wordCount());
        assertEquals("en", view.category());
        assertEquals(true, view.isActive());
        assertEquals("basic.json", view.fileName());
        assertEquals(now, view.createTime());
    }

    @Test
    void mapsCustomDictionaryFields() {
        CustomDictionary entity = new CustomDictionary();
        entity.setDictId(2);
        entity.setUserId(7);
        entity.setName("mine");
        entity.setDescription("desc");
        entity.setWordCount(5);
        entity.setIsPublic(false);
        entity.setFileUrl("/files/mine.json");
        entity.setFileName("mine.json");

        CustomDictionaryView view = DictionaryViewMapper.toCustomView(entity);

        assertEquals(2, view.dictId());
        assertEquals(7, view.userId());
        assertEquals("mine", view.name());
        assertEquals(5, view.wordCount());
        assertEquals(false, view.isPublic());
        assertEquals("mine.json", view.fileName());
    }

    @Test
    void mapsWordFields() {
        SystemDictionaryWord entity = new SystemDictionaryWord();
        entity.setWordId(3);
        entity.setDictId(1);
        entity.setWord("hello");
        entity.setTotalCount(10);
        entity.setErrorCount(2);
        entity.setDifficultyLevel(2);

        SystemDictionaryWordView view = DictionaryViewMapper.toWordView(entity);

        assertEquals(3, view.wordId());
        assertEquals(1, view.dictId());
        assertEquals("hello", view.word());
        assertEquals(10, view.totalCount());
        assertEquals(2, view.difficultyLevel());
    }

    @Test
    void nullEntityMapsToNull() {
        assertNull(DictionaryViewMapper.toSystemView(null));
        assertNull(DictionaryViewMapper.toCustomView(null));
        assertNull(DictionaryViewMapper.toWordView(null));
    }
}
