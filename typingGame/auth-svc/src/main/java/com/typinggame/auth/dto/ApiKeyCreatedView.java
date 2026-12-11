package com.typinggame.auth.dto;

import java.util.Date;
import java.util.List;

/**
 * 创建成功的响应：包含一次性明文密钥 {@code plainKey}，服务端不再保存明文，刷新后无法找回。
 */
public record ApiKeyCreatedView(
        Long id,
        Integer userId,
        String name,
        String keyPrefix,
        List<String> scopes,
        Long dailyQuota,
        Integer status,
        Date expireTime,
        Date createTime,
        String plainKey
) {
}
