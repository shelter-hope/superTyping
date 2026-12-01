-- V3: IM 大版本升级（群聊 / 语音条 / 引用回复 / 自定义表情包 / @提及）
-- 设计要点：
-- 1) 群消息沿用「每成员一行」模式：消息行 receiver_id=0 哨兵，group_id 标识归属群，
--    与单聊双写同构，复用 conversation_id 读链路与 (conversation_id, server_seq) 唯一键。
-- 2) 群会话行 target_user_id 存 -groupId（负数编码，与正数用户ID永不冲突），
--    既有 uk_user_conversation_user_target 唯一键继续保护单聊与群会话的创建幂等，无需改动键结构。
-- 3) 引用回复存「消息ID + 内容快照」：快照不随被引用消息撤回/删除联动，保证引用永远可展示。
-- 4) chat_attachment.kind 复用消息类型编码：7=语音条 8=表情包图片。

-- ---------- user_conversation：会话泛化（单聊/群聊） ----------
ALTER TABLE user_conversation
    ADD COLUMN conv_type TINYINT NOT NULL DEFAULT 1 COMMENT '会话类型 1-单聊 2-群聊',
    ADD COLUMN group_id INT NULL COMMENT '群聊会话所属群ID；单聊为NULL',
    ADD COLUMN has_mention TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否有@我未读消息 0-否 1-是';

-- ---------- friend_chat_message：群消息 + 引用 + @提及 ----------
ALTER TABLE friend_chat_message
    MODIFY COLUMN message_type INT NOT NULL COMMENT '消息类型 1-文本 2-表情 3-游戏邀请 4-战绩分享 5-图片 6-文件 7-语音条 8-自定义表情包 9-系统私信',
    ADD COLUMN group_id INT NULL COMMENT '群消息所属群ID；单聊消息为NULL',
    ADD COLUMN quote_message_id INT NULL COMMENT '引用回复的消息ID；非引用为NULL',
    ADD COLUMN quote_preview VARCHAR(200) NULL COMMENT '被引用内容快照（不随撤回联动）',
    ADD COLUMN mention_user_ids VARCHAR(500) NULL COMMENT '被@用户ID逗号分隔；含all表示@全体成员';

-- ---------- chat_group：群聊组 ----------
DROP TABLE IF EXISTS chat_group_member;
DROP TABLE IF EXISTS chat_group;
CREATE TABLE chat_group (
    id INT PRIMARY KEY AUTO_INCREMENT COMMENT '群ID',
    name VARCHAR(50) NOT NULL COMMENT '群名称',
    owner_id INT NOT NULL COMMENT '群主用户ID',
    announcement VARCHAR(500) NOT NULL DEFAULT '' COMMENT '群公告',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    KEY idx_chat_group_owner (owner_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='群聊组';

CREATE TABLE chat_group_member (
    id INT PRIMARY KEY AUTO_INCREMENT COMMENT '成员记录ID',
    group_id INT NOT NULL COMMENT '群ID',
    user_id INT NOT NULL COMMENT '成员用户ID',
    role INT NOT NULL DEFAULT 2 COMMENT '成员角色 1-群主 2-普通成员',
    is_muted TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否被群主禁言 0-否 1-是',
    join_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '加入时间',
    UNIQUE KEY uk_chat_group_member_group_user (group_id, user_id),
    KEY idx_chat_group_member_user (user_id),
    CONSTRAINT fk_chat_group_member_group FOREIGN KEY (group_id) REFERENCES chat_group(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='群成员';

-- ---------- user_sticker：用户自定义表情包 ----------
DROP TABLE IF EXISTS user_sticker;
CREATE TABLE user_sticker (
    id INT PRIMARY KEY AUTO_INCREMENT COMMENT '记录ID',
    user_id INT NOT NULL COMMENT '所属用户ID',
    attachment_id INT NOT NULL COMMENT '附件ID（chat_attachment.kind=8）',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序值，越小越靠前',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    UNIQUE KEY uk_user_sticker_user_attachment (user_id, attachment_id),
    KEY idx_user_sticker_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户自定义表情包';

-- 回滚脚本（按需手工执行）：
-- DROP TABLE IF EXISTS user_sticker;
-- DROP TABLE IF EXISTS chat_group_member;
-- DROP TABLE IF EXISTS chat_group;
-- ALTER TABLE friend_chat_message
--     DROP COLUMN mention_user_ids, DROP COLUMN quote_preview, DROP COLUMN quote_message_id,
--     DROP COLUMN group_id,
--     MODIFY COLUMN message_type INT NOT NULL COMMENT '消息类型 1-文本 2-表情 3-游戏邀请 4-战绩分享 5-图片 6-文件 9-系统私信';
-- ALTER TABLE user_conversation
--     DROP COLUMN has_mention, DROP COLUMN group_id, DROP COLUMN conv_type;
-- 注意：回滚前需先清理群会话行（target_user_id < 0 的行），否则违反单聊语义。
