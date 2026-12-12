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
 * 认证凭证实体（对应 auth_credential 表）：auth-svc 独占写入。
 * 仅存登录凭证（密码哈希、状态、凭证侧最近登录时间）；用户资料仍归 user-svc，
 * 通过 user_id 与 typing_game_user.user_info 逻辑关联（跨库无外键，由服务间校验保证一致）。
 */
@Entity
@Table(name = "auth_credential")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuthCredential {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id; // 凭证主键（自增）

    @Column(nullable = false, unique = true)
    private Integer userId; // 用户ID（逻辑关联 user_info.user_id，一人一行凭证）

    @Column(name = "password_hash", nullable = false, length = 100)
    @JsonIgnore
    private String passwordHash; // BCrypt 密码哈希，禁止序列化外泄

    private Integer status; // 凭证状态（1正常/0禁用），null 视为正常

    /**
     * 是否必须先修改密码：默认口令（种子账号）由迁移脚本置 1，修改成功后清零。
     * 登录时写入 JWT 声明，由安全过滤器在除改密/登出/me/刷新外的请求上返回 403。
     */
    @Column(name = "must_change_password", nullable = false)
    private Boolean mustChangePassword; // 1=需改密；null 兼容历史行，按 false 处理

    @Column(name = "mfa_enabled", nullable = false)
    private Boolean mfaEnabled; // 1=已启用 TOTP 双因素认证；null 兼容历史行，按 false 处理

    @Column(name = "mfa_secret", length = 255)
    @JsonIgnore
    private String mfaSecret; // TOTP 密钥密文；禁止序列化外泄

    @Column(name = "mfa_recovery_codes", length = 2048)
    @JsonIgnore
    private String mfaRecoveryCodes; // 一次性恢复码哈希（换行分隔）；禁止序列化外泄

    @Column(name = "mfa_enabled_at")
    private Date mfaEnabledAt; // 双因素认证启用时间

    @Column(name = "mfa_last_used_step")
    private Long mfaLastUsedStep; // 最近成功校验的 TOTP 步进，拒绝窗口内同一验证码重放

    @Column(name = "last_login_at")
    private Date lastLoginAt; // 最近登录时间（凭证视角，登录成功时更新）

    @Column(name = "create_time")
    private Date createTime; // 创建时间

    @Column(name = "update_time")
    private Date updateTime; // 更新时间

    public static final int STATUS_DISABLED = 0;
    public static final int STATUS_ACTIVE = 1;

    @JsonIgnore
    public boolean isDisabled() {
        return status != null && status == STATUS_DISABLED;
    }

    /** 是否处于「必须改密」状态；null 视为 false，避免历史数据升级后误锁。 */
    @JsonIgnore
    public boolean requiresPasswordChange() {
        return Boolean.TRUE.equals(mustChangePassword);
    }

    /** 是否已启用双因素认证；null（历史行）按未启用处理。 */
    @JsonIgnore
    public boolean isMfaEnabled() {
        return Boolean.TRUE.equals(mfaEnabled);
    }
}
