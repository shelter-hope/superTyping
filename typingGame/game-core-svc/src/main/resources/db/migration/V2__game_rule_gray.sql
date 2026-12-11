-- 规则灰度发布（T16）：draft 版本可按比例/白名单对用户生效，active 版本保持稳定。
ALTER TABLE game_rule_config
    ADD COLUMN gray_percent INT NOT NULL DEFAULT 0 COMMENT '灰度比例0-100（仅draft生效）' AFTER status,
    ADD COLUMN gray_user_ids TEXT NULL COMMENT '灰度白名单用户ID，逗号分隔' AFTER gray_percent;
