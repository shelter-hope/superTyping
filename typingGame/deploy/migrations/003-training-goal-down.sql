-- 回滚 user-svc V3：删除训练目标表。
-- 注意：该表只存目标本身（进度实时聚合），删除前如仍需保留历史目标请先导出。
DROP TABLE IF EXISTS training_goal;
