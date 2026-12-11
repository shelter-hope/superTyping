-- =============================================================================
-- auth-svc / typing_game_auth：开放读 API 密钥表（Flyway V2）
-- 密钥明文只在创建时返回一次；库中仅存 SHA-256 哈希与前缀，用于展示识别与校验。
-- 回滚脚本：typingGame/deploy/migrations/004-api-key-down.sql
-- =============================================================================

SET NAMES utf8mb4;

CREATE TABLE api_key (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '密钥主键',
    user_id INT NOT NULL COMMENT '归属用户ID，逻辑关联 typing_game_user.user_info.user_id',
    name VARCHAR(64) NOT NULL COMMENT '密钥名称（便于运营识别用途）',
    key_prefix VARCHAR(16) NOT NULL COMMENT '密钥前缀（kd_ + 前若干字符），用于列表展示',
    key_hash CHAR(64) NOT NULL COMMENT 'SHA-256 十六进制哈希，校验时比对',
    scopes VARCHAR(200) NOT NULL COMMENT '授权范围，逗号分隔，如 leaderboard:read,dictionary:read',
    status INT NOT NULL DEFAULT 1 COMMENT '状态 1-启用 0-吊销',
    last_used_at DATETIME NULL COMMENT '最近一次校验通过时间（节流写入）',
    expire_time DATETIME NULL COMMENT '过期时间，NULL 表示长期有效',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    UNIQUE KEY uk_api_key_hash (key_hash),
    KEY idx_api_key_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='开放读 API 密钥（auth-svc 独占写入）';
