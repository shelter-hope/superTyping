-- V4: user_conversation.conv_type 由 TINYINT 调整为 INT。
-- 原因：实体 UserConversation.convType 为 Integer（1=单聊 2=群聊），在 ddl-auto=validate 下
-- Hibernate 期望 integer，而 V3 建的是 tinyint，启动时 Schema-validation 直接失败。
-- 取值为 1/2 的枚举语义不变；与本库其它类型列（如 friend_chat_message.message_type）保持一致。
ALTER TABLE user_conversation
    MODIFY COLUMN conv_type INT NOT NULL DEFAULT 1 COMMENT '会话类型 1-单聊 2-群聊';
