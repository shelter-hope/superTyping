package com.typinggame.dto.apikey;

/**
 * 开放读 API 密钥校验请求（网关 → auth-svc 内部接口）。
 * 明文密钥只在传输中出现，auth-svc 用 SHA-256 哈希比对，不落库明文。
 */
public record ApiKeyValidationRequest(String key) {
}
