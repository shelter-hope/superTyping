package com.typinggame.dict.dto;

import java.util.Date;

/** 自定义词库对外视图。 */
public record CustomDictionaryView(
        Integer dictId,
        Integer userId,
        String name,
        String description,
        Integer wordCount,
        Boolean isPublic,
        String fileUrl,
        String fileName,
        Date createTime,
        Date updateTime
) {
}
