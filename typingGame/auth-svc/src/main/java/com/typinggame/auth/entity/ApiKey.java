package com.typinggame.auth.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;

/**
 * 开放读 API 密钥实体（对应 api_key 表）：auth-svc 独占写入。
 *
 * <p>只保存 SHA-256 哈希与前缀，明文密钥仅在创建响应中出现一次；归属关系用 user_id 逻辑关联
 * user-svc 的用户主数据（跨库无外键）。
 */
@Entity
@Table(name = "api_key")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApiKey {

    public static final int STATUS_ACTIVE = 1;
    public static final int STATUS_REVOKED = 0;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Integer userId;

    @Column(nullable = false, length = 64)
    private String name;

    @Column(name = "key_prefix", nullable = false, length = 16)
    private String keyPrefix;

    @Column(name = "key_hash", nullable = false, unique = true, length = 64)
    @JsonIgnore
    private String keyHash;

    /** 逗号分隔的授权范围，形如 leaderboard:read,dictionary:read。 */
    @Column(nullable = false, length = 200)
    private String scopes;

    /** 每日调用配额上限（Asia/Shanghai 自然日），0 表示不限额。 */
    @Column(name = "daily_quota", nullable = false)
    private Long dailyQuota;

    @Column(nullable = false)
    private Integer status;

    @Column(name = "last_used_at")
    private Date lastUsedAt;

    @Column(name = "expire_time")
    private Date expireTime;

    @Column(name = "create_time")
    private Date createTime;

    @Column(name = "update_time")
    private Date updateTime;
}
