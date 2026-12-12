-- =============================================================================
-- ai-svc / typing_game_ai：AI 调用用量与成本埋点（Flyway V2）
-- 目的：按供应商/模型落库每次 LLM 调用的 token 用量与预估费用，供后台按自然日聚合。
-- 口径：供应商未返回 usage 时 tokens 与 estimated_cost 留空，表示「用量未知」，
--       不用字符数估算 token，避免伪造成本数据。
-- =============================================================================

SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS ai_usage_record (
    id BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '记录ID',
    user_id INT NOT NULL COMMENT '用户ID（逻辑引用 user-svc）',
    conversation_id INT NULL COMMENT 'AI会话ID（逻辑引用 ai_conversation，降级时为空）',
    provider VARCHAR(32) NOT NULL COMMENT '实际供应商标识：coze / openai / none（none 表示全部不可用降级）',
    model VARCHAR(64) NULL COMMENT '实际模型名，供应商未提供时为空',
    input_tokens INT NULL COMMENT '输入 token 数，供应商未返回 usage 时为空',
    output_tokens INT NULL COMMENT '输出 token 数，供应商未返回 usage 时为空',
    estimated_cost DECIMAL(12, 6) NULL COMMENT '按供应商配置单价计算的预估费用（元），用量或单价缺失时为空',
    served TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否有供应商实际承接 1-是 0-降级兜底',
    create_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '记录创建时间',
    KEY idx_ai_usage_create_time (create_time),
    KEY idx_ai_usage_provider_time (provider, create_time),
    KEY idx_ai_usage_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 调用用量与成本记录';
