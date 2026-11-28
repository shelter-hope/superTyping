package com.typinggame.dict.dto;

import java.util.Date;

/** 系统词库对外视图（公开 / 管理 API 出站）。 */
public record SystemDictionaryView(
        Integer dictId,
        String name,
        String description,
        Integer wordCount,
        String category,
        Boolean isActive,
        String fileUrl,
        String fileName,
        Date createTime,
        Date updateTime
) {
}
