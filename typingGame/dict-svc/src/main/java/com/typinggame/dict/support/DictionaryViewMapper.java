package com.typinggame.dict.support;

import com.typinggame.dict.dto.CustomDictionaryView;
import com.typinggame.dict.dto.SystemDictionaryView;
import com.typinggame.dict.dto.SystemDictionaryWordView;
import com.typinggame.dict.entity.CustomDictionary;
import com.typinggame.dict.entity.SystemDictionary;
import com.typinggame.dict.entity.SystemDictionaryWord;

/** dict 实体 → 公开/管理 API 视图。 */
public final class DictionaryViewMapper {
    private DictionaryViewMapper() {
    }

    public static SystemDictionaryView toSystemView(SystemDictionary dict) {
        if (dict == null) {
            return null;
        }
        return new SystemDictionaryView(
                dict.getDictId(),
                dict.getName(),
                dict.getDescription(),
                dict.getWordCount(),
                dict.getCategory(),
                dict.getIsActive(),
                dict.getFileUrl(),
                dict.getFileName(),
                dict.getCreateTime(),
                dict.getUpdateTime()
        );
    }

    public static CustomDictionaryView toCustomView(CustomDictionary dict) {
        if (dict == null) {
            return null;
        }
        return new CustomDictionaryView(
                dict.getDictId(),
                dict.getUserId(),
                dict.getName(),
                dict.getDescription(),
                dict.getWordCount(),
                dict.getIsPublic(),
                dict.getFileUrl(),
                dict.getFileName(),
                dict.getCreateTime(),
                dict.getUpdateTime()
        );
    }

    public static SystemDictionaryWordView toWordView(SystemDictionaryWord word) {
        if (word == null) {
            return null;
        }
        return new SystemDictionaryWordView(
                word.getWordId(),
                word.getDictId(),
                word.getWord(),
                word.getTotalCount(),
                word.getErrorCount(),
                word.getDifficultyLevel(),
                word.getErrorRate(),
                word.getUserAvgInputTime(),
                word.getFrequency()
        );
    }
}
