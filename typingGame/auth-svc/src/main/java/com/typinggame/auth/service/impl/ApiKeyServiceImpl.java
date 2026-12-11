package com.typinggame.auth.service.impl;

import com.typinggame.auth.dto.ApiKeyCreateRequest;
import com.typinggame.auth.dto.ApiKeyCreatedView;
import com.typinggame.auth.dto.ApiKeyUsagePoint;
import com.typinggame.auth.dto.ApiKeyView;
import com.typinggame.auth.entity.ApiKey;
import com.typinggame.auth.repository.ApiKeyRepository;
import com.typinggame.auth.service.ApiKeyService;
import com.typinggame.auth.support.apikey.ApiKeySecrets;
import com.typinggame.auth.support.apikey.ApiKeyUsageTracker;
import com.typinggame.auth.support.client.UserProfileClient;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.apikey.ApiKeyValidationResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 开放读 API 密钥服务实现。
 *
 * <p>签发：校验归属用户存在（user-svc fail-closed）→ 生成随机密钥 → 只存哈希与前缀。
 * 校验：哈希精确匹配 + 状态 + 过期时间，通过后节流刷新 last_used_at（5 分钟内不重复写）。
 * 并发：依赖 key_hash 唯一索引兜底，不依赖本地缓存；多实例下吊销立即生效。
 */
@Service
public class ApiKeyServiceImpl implements ApiKeyService {

    /** last_used_at 刷新节流窗口：同一密钥 5 分钟内只写一次，避免开放读调用放大为写放大。 */
    private static final long LAST_USED_TOUCH_MILLIS = 5 * 60 * 1000L;

    private final ApiKeyRepository apiKeyRepository;
    private final UserProfileClient userProfileClient;
    private final ApiKeyUsageTracker usageTracker;

    public ApiKeyServiceImpl(ApiKeyRepository apiKeyRepository,
                             UserProfileClient userProfileClient,
                             ApiKeyUsageTracker usageTracker) {
        this.apiKeyRepository = apiKeyRepository;
        this.userProfileClient = userProfileClient;
        this.usageTracker = usageTracker;
    }

    @Override
    @Transactional
    public ApiKeyCreatedView create(ApiKeyCreateRequest request) {
        Integer userId = request.getUserId();
        if (userId == null || userId <= 0) {
            throw BusinessException.badRequest("归属用户不能为空");
        }
        String name = request.getName() == null ? "" : request.getName().trim();
        if (name.length() < 2 || name.length() > 64) {
            throw BusinessException.badRequest("密钥名称长度必须在2-64个字符之间");
        }
        List<String> scopes = normalizeScopes(request.getScopes());

        // 归属用户必须真实存在：key 是长期凭证，不能指向不存在的账号
        if (userProfileClient.getById(userId) == null) {
            throw BusinessException.badRequest("归属用户不存在");
        }

        String plainKey = ApiKeySecrets.generate();
        Date now = new Date();
        ApiKey entity = new ApiKey();
        entity.setUserId(userId);
        entity.setName(name);
        entity.setKeyPrefix(ApiKeySecrets.displayPrefix(plainKey));
        entity.setKeyHash(ApiKeySecrets.hash(plainKey));
        entity.setScopes(String.join(",", scopes));
        entity.setDailyQuota(request.getDailyQuota() == null ? 0L : request.getDailyQuota());
        entity.setStatus(ApiKey.STATUS_ACTIVE);
        entity.setExpireTime(request.getExpireDays() == null
                ? null
                : new Date(now.getTime() + request.getExpireDays() * 24L * 60 * 60 * 1000));
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        ApiKey saved = apiKeyRepository.save(entity);

        return new ApiKeyCreatedView(saved.getId(), saved.getUserId(), saved.getName(), saved.getKeyPrefix(),
                scopes, saved.getDailyQuota(), saved.getStatus(), saved.getExpireTime(), saved.getCreateTime(),
                plainKey);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ApiKeyView> list(Integer userId, int page, int pageSize) {
        if (userId == null || userId <= 0) {
            throw BusinessException.badRequest("归属用户不能为空");
        }
        int safePage = Math.max(page, 1);
        int safePageSize = Math.min(Math.max(pageSize, 1), 100);
        Page<ApiKey> pageData = apiKeyRepository.findByUserIdOrderByIdDesc(userId,
                PageRequest.of(safePage - 1, safePageSize));
        // 一次 multiGet 汇总整页用量，避免逐行访问 Redis
        Map<Long, ApiKeyUsageTracker.UsageSummary> usage = usageTracker.summarize(
                pageData.getContent().stream().map(ApiKey::getId).toList());
        return pageData.map(entity -> {
            ApiKeyUsageTracker.UsageSummary summary = usage.getOrDefault(entity.getId(),
                    ApiKeyUsageTracker.UsageSummary.EMPTY);
            return ApiKeyView.from(entity, summary.todayCalls(), summary.last7dCalls());
        });
    }

    @Override
    @Transactional
    public void revoke(Long id) {
        if (id == null) {
            throw BusinessException.badRequest("密钥ID不能为空");
        }
        ApiKey entity = apiKeyRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("密钥不存在"));
        if (entity.getStatus() != null && entity.getStatus() == ApiKey.STATUS_REVOKED) {
            return; // 幂等：重复吊销不报错
        }
        entity.setStatus(ApiKey.STATUS_REVOKED);
        entity.setUpdateTime(new Date());
        apiKeyRepository.save(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ApiKeyUsagePoint> usage(Long id, int days) {
        if (id == null) {
            throw BusinessException.badRequest("密钥ID不能为空");
        }
        // 先确认密钥存在，避免对任意 ID 返回空明细掩盖越权/误输入
        apiKeyRepository.findById(id).orElseThrow(() -> BusinessException.notFound("密钥不存在"));
        return usageTracker.daily(id, days).stream()
                .map(point -> new ApiKeyUsagePoint(point.date(), point.calls()))
                .toList();
    }

    @Override
    @Transactional
    public ApiKeyValidationResponse validate(String plainKey) {
        if (plainKey == null || plainKey.isBlank() || plainKey.length() > ApiKeySecrets.MAX_KEY_LENGTH) {
            return ApiKeyValidationResponse.invalid();
        }
        Optional<ApiKey> found = apiKeyRepository.findByKeyHash(ApiKeySecrets.hash(plainKey.trim()));
        if (found.isEmpty()) {
            return ApiKeyValidationResponse.invalid();
        }
        ApiKey entity = found.get();
        if (entity.getStatus() == null || entity.getStatus() != ApiKey.STATUS_ACTIVE) {
            return ApiKeyValidationResponse.invalid();
        }
        Date now = new Date();
        if (entity.getExpireTime() != null && entity.getExpireTime().before(now)) {
            return ApiKeyValidationResponse.invalid();
        }
        List<String> scopes = parseScopes(entity.getScopes());
        // 配额在 touch 之前判定：超限请求不刷新最近使用时间，也不计入当日用量
        ApiKeyUsageTracker.QuotaDecision quota = usageTracker.tryAcquire(entity.getId(), entity.getDailyQuota());
        if (!quota.allowed()) {
            return new ApiKeyValidationResponse(true, entity.getId(), entity.getUserId(), scopes, true);
        }
        apiKeyRepository.touchLastUsed(entity.getId(), now, new Date(now.getTime() - LAST_USED_TOUCH_MILLIS));
        return new ApiKeyValidationResponse(true, entity.getId(), entity.getUserId(), scopes, false);
    }

    private static List<String> normalizeScopes(List<String> requested) {
        try {
            return ApiKeySecrets.normalizeScopes(requested);
        } catch (IllegalArgumentException ex) {
            throw BusinessException.badRequest(ex.getMessage());
        }
    }

    private static List<String> parseScopes(String scopes) {
        if (scopes == null || scopes.isBlank()) {
            return List.of();
        }
        return List.of(scopes.split(","));
    }
}
