-- =============================================================================
-- 001-auth-credential-down.sql：001-auth-credential-up.sql 的回滚脚本
--
-- 清空 auth-svc 凭证表，认证回退到 user-svc（user_info.password 未删除，仍可登录）。
-- 说明：user_info.password 列在过渡期保留不删（计划 8.2 兼容承诺），
--       其下线删除属于后续独立迁移，不在本对脚本职责内。
-- =============================================================================

USE typing_game_auth;

TRUNCATE TABLE auth_credential;
