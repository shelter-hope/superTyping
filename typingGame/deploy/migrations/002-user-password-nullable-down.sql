-- =============================================================================
-- 002-user-password-nullable-down.sql：002-user-password-nullable-up.sql 的回滚脚本
--
-- 前置条件（顺序不可颠倒）：先补齐 password 为 NULL 的行（如 2025 之后经 auth-svc
-- 注册的新用户），否则 NOT NULL 约束生效时 ALTER 失败。补值策略二选一：
--   1. 回退认证到 user-svc 前，先把 auth_credential.password_hash 回写：
--      UPDATE typing_game_user.user_info u
--      JOIN typing_game_auth.auth_credential c ON c.user_id = u.user_id
--      SET u.password = c.password_hash
--      WHERE u.password IS NULL;
--   2. 无法回写的账号（凭证缺失）只能删除或手工置临时密码后再执行回滚。
-- =============================================================================

USE typing_game_user;

ALTER TABLE user_info
    MODIFY COLUMN password VARCHAR(100) NOT NULL COMMENT '加密密码（bcrypt）';
