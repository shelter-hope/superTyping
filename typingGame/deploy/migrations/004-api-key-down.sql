-- 回滚 auth-svc V2：删除开放读 API 密钥表。
-- 注意：删除后所有已签发密钥立即失效，第三方调用方会收到 401，请先通知并停用相关集成。
DROP TABLE IF EXISTS api_key;
