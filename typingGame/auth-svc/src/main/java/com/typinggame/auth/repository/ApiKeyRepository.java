package com.typinggame.auth.repository;

import com.typinggame.auth.entity.ApiKey;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Date;
import java.util.Optional;

/**
 * 开放读 API 密钥仓储：key_hash 唯一，校验按哈希精确定位；管理端按用户分页查看。
 */
public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {

    Optional<ApiKey> findByKeyHash(String keyHash);

    Page<ApiKey> findByUserIdOrderByIdDesc(Integer userId, Pageable pageable);

    /**
     * 节流刷新最近使用时间：同一密钥在 staleBefore 之后不再重复写，避免每次开放调用都产生一次行更新。
     */
    @Modifying
    @Query("update ApiKey k set k.lastUsedAt = :now "
            + "where k.id = :id and (k.lastUsedAt is null or k.lastUsedAt < :staleBefore)")
    int touchLastUsed(@Param("id") Long id, @Param("now") Date now, @Param("staleBefore") Date staleBefore);

    /** 账号注销：删除该用户全部开放 API 密钥（含已吊销记录）。 */
    void deleteByUserId(Integer userId);
}
