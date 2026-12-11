package com.typinggame.auth.dto;

/**
 * 开放读 API Key 单日调用量（管理端展示，日期为 Asia/Shanghai 自然日）。
 */
public record ApiKeyUsagePoint(String date, long calls) {
}
