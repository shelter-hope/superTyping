-- =============================================================================
-- user-svc / typing_game_user V2：user_info.password 放宽为可空
--
-- 背景：认证签发迁移至 auth-svc（工作台演进计划 Phase 2.2）后，注册建用户改由
-- auth-svc 经 /api/v1/internal/users 调用，user-svc 只维护用户主数据、不再写密码列；
-- 密码哈希唯一归属 typing_game_auth.auth_credential.password_hash。
--
-- 兼容性：存量行不受影响（列值原样保留，admin/test 种子账号密码仍在）；
--         新建用户该列为 NULL，登录校验只发生在 auth-svc，不受此列影响。
-- 回滚：见 deploy/migrations/002-user-password-nullable-down.sql
--       （回滚前需先把 password 为 NULL 的行补齐非空值，否则违反 NOT NULL 约束）。
-- =============================================================================

ALTER TABLE user_info
    MODIFY COLUMN password VARCHAR(100) NULL COMMENT '加密密码（bcrypt）；认证迁 auth-svc 后新用户为空，凭证以 auth_credential 为准';
