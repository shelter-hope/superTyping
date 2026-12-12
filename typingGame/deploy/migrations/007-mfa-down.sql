-- 回滚 auth-svc V5__mfa.sql：删除全部 MFA 绑定与凭证新增列。
-- 注意：执行后所有已启用 MFA 的账号将退化为单因素登录，需提前通知用户并评估风险；
-- 该操作不可恢复 MFA 密钥与恢复码，用户需重新绑定。
ALTER TABLE auth_credential
    DROP COLUMN mfa_last_used_step,
    DROP COLUMN mfa_enabled_at,
    DROP COLUMN mfa_recovery_codes,
    DROP COLUMN mfa_secret,
    DROP COLUMN mfa_enabled;
