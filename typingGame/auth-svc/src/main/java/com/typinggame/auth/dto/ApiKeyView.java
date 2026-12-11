package com.typinggame.auth.dto;

import com.typinggame.auth.entity.ApiKey;

import java.util.Arrays;
import java.util.Date;
import java.util.List;

/**
 * API Key 管理端视图：不含明文与哈希，只暴露识别信息与状态。
 */
public record ApiKeyView(
        Long id,
        Integer userId,
        String name,
        String keyPrefix,
        List<String> scopes,
        Long dailyQuota,
        Integer status,
        Date lastUsedAt,
        Date expireTime,
        Date createTime,
        long todayCalls,
        long last7dCalls
) {

    public static ApiKeyView from(ApiKey entity) {
        return from(entity, 0L, 0L);
    }

    /** 列表视图携带 Redis 统计的今日与近 7 天调用量；统计缺失时由调用方传 0。 */
    public static ApiKeyView from(ApiKey entity, long todayCalls, long last7dCalls) {
        List<String> scopeList = entity.getScopes() == null || entity.getScopes().isBlank()
                ? List.of()
                : Arrays.stream(entity.getScopes().split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        return new ApiKeyView(entity.getId(), entity.getUserId(), entity.getName(), entity.getKeyPrefix(),
                scopeList, entity.getDailyQuota(), entity.getStatus(), entity.getLastUsedAt(), entity.getExpireTime(),
                entity.getCreateTime(), todayCalls, last7dCalls);
    }
}
