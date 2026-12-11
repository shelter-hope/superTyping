-- =============================================================================
-- auth-svc / typing_game_auth：开放读 API Key 每日调用配额（Flyway V4）
-- 0 表示不限额；配额由 auth-svc 校验时按 Asia/Shanghai 自然日在 Redis 原子计数，
-- 超限后网关返回 429，与「密钥无效 401」「scope 不足 403」区分。
-- 回滚脚本：typingGame/deploy/migrations/006-api-key-daily-quota-down.sql
-- =============================================================================

SET NAMES utf8mb4;

ALTER TABLE api_key
    ADD COLUMN daily_quota BIGINT NOT NULL DEFAULT 0 COMMENT '每日调用配额上限（Asia/Shanghai 自然日），0=不限额' AFTER scopes;
