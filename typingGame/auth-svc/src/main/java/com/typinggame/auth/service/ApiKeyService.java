package com.typinggame.auth.service;

import com.typinggame.auth.dto.ApiKeyCreateRequest;
import com.typinggame.auth.dto.ApiKeyCreatedView;
import com.typinggame.auth.dto.ApiKeyUsagePoint;
import com.typinggame.auth.dto.ApiKeyView;
import com.typinggame.dto.apikey.ApiKeyValidationResponse;
import org.springframework.data.domain.Page;

import java.util.List;

/**
 * 开放读 API 密钥领域服务：签发、查看、吊销与校验。
 *
 * <p>安全边界：明文只在 {@link #create} 返回一次；校验只按 SHA-256 哈希比对，不记录明文。
 */
public interface ApiKeyService {

    /** 创建密钥（管理员代指定用户签发），返回含一次性明文的视图。 */
    ApiKeyCreatedView create(ApiKeyCreateRequest request);

    /** 按用户分页查看密钥（不含明文与哈希）。 */
    Page<ApiKeyView> list(Integer userId, int page, int pageSize);

    /** 吊销密钥（幂等）：不存在抛 404，已吊销再调用无副作用。 */
    void revoke(Long id);

    /** 单密钥最近 days 天调用量明细（含今日，days 收敛到 1–30）；密钥不存在抛 404。 */
    List<ApiKeyUsagePoint> usage(Long id, int days);

    /** 校验明文密钥；无效、吊销、过期统一返回 valid=false。 */
    ApiKeyValidationResponse validate(String plainKey);
}
