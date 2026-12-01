-- =============================================================================
-- auth-svc / typing_game_auth 初始 schema（Flyway V1）
-- 仅凭证域表：auth_credential。用户主数据仍在 typing_game_user.user_info，
-- 通过 user_id 逻辑关联（跨 schema 禁止外键，见 verify-migrations 门禁约束）。
-- =============================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS auth_credential;
CREATE TABLE auth_credential (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '凭证主键',
    user_id INT NOT NULL COMMENT '用户ID，逻辑关联 typing_game_user.user_info.user_id',
    password_hash VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码哈希',
    status INT NOT NULL DEFAULT 1 COMMENT '凭证状态 1-正常 0-禁用',
    last_login_at DATETIME NULL COMMENT '最近登录时间（凭证视角）',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    UNIQUE KEY uk_auth_credential_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='认证凭证表（auth-svc 独占写入）';

SET FOREIGN_KEY_CHECKS = 1;
