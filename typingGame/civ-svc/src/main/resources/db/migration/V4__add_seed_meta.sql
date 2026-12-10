-- =============================================================================
-- civ-svc 种子版本表（Flyway V4）
-- 记录已灌入的种子版本；多实例同时启动时只有一个实例能插入版本行，
-- 另一个实例在唯一键冲突后回滚并跳过，避免重复灌库与主键冲突失败。
-- 表结构为启动灌库元数据，不承载业务查询。
-- =============================================================================

CREATE TABLE IF NOT EXISTS civ_seed_meta (
    seed_version VARCHAR(64) NOT NULL COMMENT '种子版本（来自 seed/civ-tree.json 的 version）',
    applied_at   DATETIME    NOT NULL COMMENT '灌库时间',
    PRIMARY KEY (seed_version)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '文明树种子版本';
