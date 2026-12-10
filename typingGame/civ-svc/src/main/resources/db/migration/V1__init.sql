-- =============================================================================
-- civ-svc / typing_game_civ 初始 schema（Flyway V1）
-- 三张表：时代、技术领域、技术节点。
-- 节点内容由应用启动时的 CivSeedRunner 从 classpath:seed/civ-tree.json 灌入，
-- 因此本文件只负责结构，避免 SQL 与内容维护两处漂移。
-- =============================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS civ_tech_node;
DROP TABLE IF EXISTS civ_domain;
DROP TABLE IF EXISTS civ_era;

CREATE TABLE civ_era (
    id VARCHAR(32) PRIMARY KEY COMMENT '时代ID',
    name VARCHAR(64) NOT NULL COMMENT '时代名称',
    start_year INT NOT NULL COMMENT '起始年份，负数表示公元前',
    end_year INT NOT NULL COMMENT '结束年份',
    summary VARCHAR(500) NULL COMMENT '时代概述',
    color VARCHAR(16) NOT NULL COMMENT '主题色',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '时间轴排序，越小越早'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='文明树时代';

CREATE TABLE civ_domain (
    id VARCHAR(32) PRIMARY KEY COMMENT '领域ID',
    name VARCHAR(64) NOT NULL COMMENT '领域名称',
    description VARCHAR(500) NULL COMMENT '领域说明',
    color VARCHAR(16) NOT NULL COMMENT '分支颜色',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '分支角度排序'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='文明树技术领域';

CREATE TABLE civ_tech_node (
    id VARCHAR(64) PRIMARY KEY COMMENT '技术节点ID',
    era_id VARCHAR(32) NOT NULL COMMENT '所属时代ID',
    domain_id VARCHAR(32) NOT NULL COMMENT '所属领域ID',
    parent_id VARCHAR(64) NULL COMMENT '依赖的前置技术节点ID',
    name VARCHAR(100) NOT NULL COMMENT '技术名称',
    year_label VARCHAR(64) NOT NULL COMMENT '年份展示文本',
    year_value INT NOT NULL COMMENT '年份数值，负数表示公元前',
    summary VARCHAR(1000) NULL COMMENT '一句话摘要',
    principle TEXT NULL COMMENT '科学原理',
    necessity TEXT NULL COMMENT '必然出现的底层原因',
    impact TEXT NULL COMMENT '对文明的影响',
    materials_json JSON NULL COMMENT '学习资料 JSON 数组',
    tags_json JSON NULL COMMENT '标签 JSON 数组',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '同层排序',
    KEY idx_civ_node_era (era_id),
    KEY idx_civ_node_domain (domain_id),
    KEY idx_civ_node_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='文明树技术节点';

SET FOREIGN_KEY_CHECKS = 1;

ALTER TABLE civ_tech_node ADD CONSTRAINT fk_civ_node_era FOREIGN KEY (era_id) REFERENCES civ_era(id) ON DELETE CASCADE;
ALTER TABLE civ_tech_node ADD CONSTRAINT fk_civ_node_domain FOREIGN KEY (domain_id) REFERENCES civ_domain(id) ON DELETE CASCADE;
