-- =============================================================================
-- 001-auth-credential-up.sql：存量登录凭证迁移（auth-svc 接管认证的数据准备）
--
-- 方向：typing_game_user.user_info（username/password/status/last_login_time）
--      → typing_game_auth.auth_credential（user_id/password_hash/status/last_login_at）
--
-- 执行时机（顺序不可颠倒）：
--   1. 先启动 auth-svc（或其 Flyway V1/V3 均已执行），确保 auth_credential 表与
--      must_change_password 列已存在；
--   2. 再执行本脚本完成存量凭证搬运；
--   3. 最后才进行网关 /api/v1/auth/** 切流。新装环境（空 user_info）执行本脚本为空操作，属预期。
--
-- 幂等性：两步写法可重复执行——先按 user_id 覆盖已有凭证，再补齐缺失凭证；
--         每次执行都会用 user_info 当前密码覆盖凭证侧哈希（以 user_info 为准的过渡期双写语义）。
--
-- 验证：
--   SELECT COUNT(*) FROM typing_game_user.user_info WHERE password IS NOT NULL AND password <> '';
--   SELECT COUNT(*) FROM typing_game_auth.auth_credential;   -- 两值应一致（多次执行后仍一致）
-- =============================================================================

USE typing_game_auth;

-- 第一步：已有凭证的用户，用 user_info 当前密码覆盖；仍为种子默认口令的标记为需改密
UPDATE auth_credential c
JOIN typing_game_user.user_info u ON u.user_id = c.user_id
SET c.password_hash = u.password,
    c.status        = COALESCE(u.status, 1),
    c.last_login_at = u.last_login_time,
    c.must_change_password = CASE WHEN u.password IN (
        '$2a$10$ErIkTsllHveFnbk9lyrjsuzfvEJX0SpFtIfDp/BEJgCgDxKxsfP/u',
        '$2a$10$WhFNEMcnX8WkaxtDFrJICuEXesfhIj8WKAKhf0XU5wnz1r4Hzr9xS'
    ) THEN 1 ELSE 0 END
WHERE u.password IS NOT NULL AND u.password <> '';

-- 第二步：补齐尚无凭证的用户；NOT EXISTS 保证重复执行不重复插入
INSERT INTO auth_credential (user_id, password_hash, status, last_login_at, must_change_password)
SELECT u.user_id, u.password, COALESCE(u.status, 1), u.last_login_time,
       CASE WHEN u.password IN (
           '$2a$10$ErIkTsllHveFnbk9lyrjsuzfvEJX0SpFtIfDp/BEJgCgDxKxsfP/u',
           '$2a$10$WhFNEMcnX8WkaxtDFrJICuEXesfhIj8WKAKhf0XU5wnz1r4Hzr9xS'
       ) THEN 1 ELSE 0 END
FROM typing_game_user.user_info u
WHERE u.password IS NOT NULL AND u.password <> ''
  AND NOT EXISTS (SELECT 1 FROM auth_credential c WHERE c.user_id = u.user_id);
