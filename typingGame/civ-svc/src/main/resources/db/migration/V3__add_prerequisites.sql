-- =============================================================================
-- civ-svc 学科复合改造（Flyway V3）
-- 1. 为技术节点增加跨领域前置关系（多对多，JSON 数组）；
-- 2. 清空种子三表，让 CivTreeService.ensureSeed() 在新结构上重新灌入
--    8 个领域（含基础科学）、198 个节点与前置映射。
-- 顺序：先节点，再领域，最后时代（节点对二者有外键）。
-- =============================================================================

ALTER TABLE civ_tech_node ADD COLUMN prerequisites_json JSON NULL COMMENT '跨领域前置技术与基础学科 id 列表';

DELETE FROM civ_tech_node;
DELETE FROM civ_domain;
DELETE FROM civ_era;
