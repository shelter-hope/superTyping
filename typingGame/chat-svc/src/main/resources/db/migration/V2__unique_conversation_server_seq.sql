-- V2：会话内 server_seq 唯一约束。
-- 意图：并发发送消息时服务端按 max(server_seq)+1 取号会产生撞号，导致会话内消息顺序错乱；
-- 由数据库唯一键兜底，写入方捕获冲突后重读序号重试（见 SendMessageService）。
-- 回滚：ALTER TABLE friend_chat_message DROP INDEX uk_friend_chat_message_conv_seq;
-- 兼容性：存量数据若已有 (conversation_id, server_seq) 重复需先清理重复行再加键；
--         server_seq 为 NULL 的历史行不受唯一键影响（MySQL 唯一索引允许多个 NULL）。
ALTER TABLE friend_chat_message
    ADD UNIQUE KEY uk_friend_chat_message_conv_seq (conversation_id, server_seq);
