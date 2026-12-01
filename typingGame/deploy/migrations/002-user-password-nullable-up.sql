-- =============================================================================
-- 002-user-password-nullable-up.sql：user_info.password 放宽为可空
--
-- 配套：user-svc/src/main/resources/db/migration/V2__user_info_password_nullable.sql
-- 背景：注册建用户改由 auth-svc 经 /api/v1/internal/users 承接（不写密码列），
--       密码哈希唯一归属 typing_game_auth.auth_credential。
-- 幂等性：MODIFY COLUMN 可重复执行。
-- =============================================================================

USE typing_game_user;

ALTER TABLE user_info
    MODIFY COLUMN password VARCHAR(100) NULL COMMENT '加密密码（bcrypt）；认证迁 auth-svc 后新用户为空，凭证以 auth_credential 为准';
