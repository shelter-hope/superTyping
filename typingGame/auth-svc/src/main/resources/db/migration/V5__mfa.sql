-- MFA（TOTP 双因素认证）：凭证表增加启用状态、加密密钥、一次性恢复码与防重放步进。
--
-- 兼容性：新增列均有默认值或允许 NULL，旧版本服务忽略这些列即可运行；
-- 已签发令牌不含 MFA 声明，按未启用处理，不影响滚动升级期间登录。
-- 回滚：见 deploy/migrations/007-mfa-down.sql（会删除全部 MFA 绑定，需提前通知用户）。
ALTER TABLE auth_credential
    ADD COLUMN mfa_enabled TINYINT(1) NOT NULL DEFAULT 0
        COMMENT '1=已启用 TOTP 双因素认证' AFTER must_change_password,
    ADD COLUMN mfa_secret VARCHAR(255) NULL
        COMMENT 'TOTP 密钥密文（AES-GCM，Base64 编码 iv+密文）' AFTER mfa_enabled,
    ADD COLUMN mfa_recovery_codes VARCHAR(2048) NULL
        COMMENT '一次性恢复码 BCrypt 哈希，按换行分隔；使用后立即移除' AFTER mfa_secret,
    ADD COLUMN mfa_enabled_at DATETIME NULL
        COMMENT '双因素认证启用时间' AFTER mfa_recovery_codes,
    ADD COLUMN mfa_last_used_step BIGINT NULL
        COMMENT '最近一次成功校验的 TOTP 时间步进，用于拒绝同一验证码重放' AFTER mfa_enabled_at;
