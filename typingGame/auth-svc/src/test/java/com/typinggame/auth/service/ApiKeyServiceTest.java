package com.typinggame.auth.service;

import com.typinggame.auth.dto.ApiKeyCreateRequest;
import com.typinggame.auth.dto.ApiKeyCreatedView;
import com.typinggame.auth.dto.ApiKeyUsagePoint;
import com.typinggame.auth.dto.ApiKeyView;
import com.typinggame.auth.entity.ApiKey;
import com.typinggame.auth.repository.ApiKeyRepository;
import com.typinggame.auth.service.impl.ApiKeyServiceImpl;
import com.typinggame.auth.support.apikey.ApiKeySecrets;
import com.typinggame.auth.support.apikey.ApiKeyUsageTracker;
import com.typinggame.auth.support.client.UserProfileClient;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.apikey.ApiKeyValidationResponse;
import com.typinggame.dto.user.UserProfileDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 开放读 API Key 服务单测：签发只存哈希、一次性明文、scope 校验、吊销幂等、过期/吊销拒绝。
 */
class ApiKeyServiceTest {

    private ApiKeyRepository repository;
    private UserProfileClient userProfileClient;
    private ApiKeyUsageTracker usageTracker;
    private ApiKeyServiceImpl service;

    @BeforeEach
    void setUp() {
        repository = Mockito.mock(ApiKeyRepository.class);
        userProfileClient = Mockito.mock(UserProfileClient.class);
        usageTracker = Mockito.mock(ApiKeyUsageTracker.class);
        service = new ApiKeyServiceImpl(repository, userProfileClient, usageTracker);
    }

    private ApiKeyCreateRequest request(String name, List<String> scopes, Integer expireDays) {
        ApiKeyCreateRequest request = new ApiKeyCreateRequest();
        request.setUserId(7);
        request.setName(name);
        request.setScopes(scopes);
        request.setExpireDays(expireDays);
        return request;
    }

    @Test
    void createStoresOnlyHashAndReturnsPlainKeyOnce() {
        when(userProfileClient.getById(7)).thenReturn(Mockito.mock(UserProfileDTO.class));
        when(repository.save(any(ApiKey.class))).thenAnswer(invocation -> {
            ApiKey entity = invocation.getArgument(0);
            entity.setId(99L);
            return entity;
        });

        ApiKeyCreateRequest createRequest = request("报表集成", null, 30);
        createRequest.setDailyQuota(1200L);
        ApiKeyCreatedView created = service.create(createRequest);

        ArgumentCaptor<ApiKey> captor = ArgumentCaptor.forClass(ApiKey.class);
        verify(repository).save(captor.capture());
        ApiKey saved = captor.getValue();

        assertNotNull(created.plainKey());
        assertTrue(created.plainKey().startsWith(ApiKeySecrets.PREFIX));
        assertNotEquals(created.plainKey(), saved.getKeyHash(), "库中不得出现明文");
        assertEquals(ApiKeySecrets.hash(created.plainKey()), saved.getKeyHash());
        assertEquals(created.plainKey().substring(0, 10), saved.getKeyPrefix());
        assertEquals("leaderboard:read,dictionary:read", saved.getScopes());
        assertEquals(1200L, saved.getDailyQuota());
        assertEquals(1200L, created.dailyQuota());
        assertEquals(ApiKey.STATUS_ACTIVE, saved.getStatus());
        assertNotNull(saved.getExpireTime());
        assertNotNull(created.createTime());
    }

    @Test
    void createRejectsUnknownUserWithoutPersisting() {
        when(userProfileClient.getById(7)).thenReturn(null);

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.create(request("报表集成", null, null)));

        assertEquals(400, error.getCode());
        verify(repository, never()).save(any(ApiKey.class));
    }

    @Test
    void createRejectsUnsupportedScope() {
        when(userProfileClient.getById(7)).thenReturn(Mockito.mock(UserProfileDTO.class));

        BusinessException error = assertThrows(BusinessException.class,
                () -> service.create(request("报表集成", List.of("admin:write"), null)));

        assertEquals(400, error.getCode());
        verify(repository, never()).save(any(ApiKey.class));
    }

    @Test
    void validateActiveKeyReturnsScopesAndTouchesLastUsed() {
        String plainKey = ApiKeySecrets.generate();
        ApiKey entity = activeKey(plainKey);
        when(repository.findByKeyHash(ApiKeySecrets.hash(plainKey))).thenReturn(Optional.of(entity));
        when(usageTracker.tryAcquire(42L, 0L)).thenReturn(ApiKeyUsageTracker.QuotaDecision.ALLOWED);

        ApiKeyValidationResponse response = service.validate(plainKey);

        assertTrue(response.valid());
        assertFalse(response.quotaExceeded());
        assertEquals(7, response.userId());
        assertEquals(List.of("leaderboard:read", "dictionary:read"), response.scopes());
        verify(repository).touchLastUsed(eq(42L), any(Date.class), any(Date.class));
        verify(usageTracker).tryAcquire(42L, 0L);
    }

    @Test
    void validateReturnsQuotaExceededWithoutTouchingLastUsed() {
        String plainKey = ApiKeySecrets.generate();
        ApiKey entity = activeKey(plainKey);
        entity.setDailyQuota(100L);
        when(repository.findByKeyHash(ApiKeySecrets.hash(plainKey))).thenReturn(Optional.of(entity));
        when(usageTracker.tryAcquire(42L, 100L)).thenReturn(ApiKeyUsageTracker.QuotaDecision.EXCEEDED);

        ApiKeyValidationResponse response = service.validate(plainKey);

        assertTrue(response.valid(), "密钥本身有效，只是当日配额用尽");
        assertTrue(response.quotaExceeded());
        verify(repository, never()).touchLastUsed(anyLong(), any(Date.class), any(Date.class));
    }

    @Test
    void validateRejectsUnknownRevokedAndExpiredKeys() {
        String plain = ApiKeySecrets.generate();
        when(repository.findByKeyHash(ApiKeySecrets.hash(plain))).thenReturn(Optional.empty());
        assertFalse(service.validate(plain).valid());

        ApiKey revoked = activeKey(plain);
        revoked.setStatus(ApiKey.STATUS_REVOKED);
        when(repository.findByKeyHash(ApiKeySecrets.hash(plain))).thenReturn(Optional.of(revoked));
        assertFalse(service.validate(plain).valid());

        ApiKey expired = activeKey(plain);
        expired.setExpireTime(new Date(System.currentTimeMillis() - 1000));
        when(repository.findByKeyHash(ApiKeySecrets.hash(plain))).thenReturn(Optional.of(expired));
        assertFalse(service.validate(plain).valid());

        assertFalse(service.validate(null).valid());
        assertFalse(service.validate("  ").valid());
        verify(repository, never()).touchLastUsed(anyLong(), any(Date.class), any(Date.class));
        verify(usageTracker, never()).tryAcquire(anyLong(), any());
    }

    @Test
    void revokeIsIdempotentAndMissingKeyIs404() {
        ApiKey entity = activeKey(ApiKeySecrets.generate());
        when(repository.findById(42L)).thenReturn(Optional.of(entity));

        service.revoke(42L);
        assertEquals(ApiKey.STATUS_REVOKED, entity.getStatus());

        service.revoke(42L);
        assertEquals(ApiKey.STATUS_REVOKED, entity.getStatus());

        when(repository.findById(404L)).thenReturn(Optional.empty());
        BusinessException error = assertThrows(BusinessException.class, () -> service.revoke(404L));
        assertEquals(404, error.getCode());
    }

    @Test
    void listClampsPaginationAndMapsViews() {
        ApiKey entity = activeKey(ApiKeySecrets.generate());
        when(repository.findByUserIdOrderByIdDesc(eq(7), any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(entity), PageRequest.of(0, 100), 1));
        when(usageTracker.summarize(Mockito.anyCollection()))
                .thenReturn(Map.of(42L, new ApiKeyUsageTracker.UsageSummary(5L, 12L)));

        Page<ApiKeyView> page = service.list(7, 0, 500);

        assertEquals(1, page.getTotalElements());
        assertEquals(0, page.getNumber());
        assertEquals(5L, page.getContent().get(0).todayCalls());
        assertEquals(12L, page.getContent().get(0).last7dCalls());
        verify(repository).findByUserIdOrderByIdDesc(7, PageRequest.of(0, 100));
    }

    @Test
    void usageReturnsDailyPointsAndRejectsMissingKey() {
        when(repository.findById(42L)).thenReturn(Optional.of(activeKey(ApiKeySecrets.generate())));
        when(usageTracker.daily(42L, 7))
                .thenReturn(List.of(new ApiKeyUsageTracker.DailyUsage("2026-12-09", 2L),
                        new ApiKeyUsageTracker.DailyUsage("2026-12-10", 3L)));

        List<ApiKeyUsagePoint> points = service.usage(42L, 7);

        assertEquals(2, points.size());
        assertEquals("2026-12-10", points.get(1).date());
        assertEquals(3L, points.get(1).calls());

        when(repository.findById(404L)).thenReturn(Optional.empty());
        BusinessException error = assertThrows(BusinessException.class, () -> service.usage(404L, 7));
        assertEquals(404, error.getCode());
    }

    private ApiKey activeKey(String plainKey) {
        ApiKey entity = new ApiKey();
        entity.setId(42L);
        entity.setUserId(7);
        entity.setName("集成");
        entity.setKeyPrefix(ApiKeySecrets.displayPrefix(plainKey));
        entity.setKeyHash(ApiKeySecrets.hash(plainKey));
        entity.setScopes("leaderboard:read,dictionary:read");
        entity.setDailyQuota(0L);
        entity.setStatus(ApiKey.STATUS_ACTIVE);
        entity.setLastUsedAt(null);
        entity.setExpireTime(null);
        entity.setCreateTime(new Date());
        return entity;
    }

    @Test
    void generatedKeysAreUniqueAndHashedDeterministically() {
        String first = ApiKeySecrets.generate();
        String second = ApiKeySecrets.generate();

        assertNotEquals(first, second);
        assertEquals(ApiKeySecrets.hash(first), ApiKeySecrets.hash(first));
        assertEquals(64, ApiKeySecrets.hash(first).length());
    }
}
