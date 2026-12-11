-- =============================================================================
-- 005-recompute-user-summary.sql：按 game_record 重算 user_info 历史进度快照
--
-- 背景：早期版本把 user_info.avg_speed / avg_accuracy 写成「最近一局」值，
--       与指标字典定义的「历史全量按场次加权平均」不一致；本脚本按唯一事实源
--       typing_game_game.game_record 重算，口径见 docs/overview/metrics-dictionary.md §3.4。
--
-- 口径（与 user-svc InternalUserServiceImpl.applyGameSummary 一致）：
--   game_num     = 对局总数
--   avg_speed    = AVG(game_record.avg_speed)，保留 2 位小数
--   avg_accuracy = AVG(game_record.avg_accuracy)，保留 2 位小数
--   peak_accuracy= MAX(game_record.peak_accuracy)
--   best_score   = MAX(game_record.total_score)
--   best_round / best_speed / best_accuracy = 最高分那一局的 round_num / peak_speed / peak_accuracy
--     （分数并列时取 record_id 最小的一局，与增量更新「仅严格大于才覆盖」的行为一致）
--
-- 执行时机：
--   1. 先备份 typing_game_user.user_info（或整库快照）；
--   2. 低峰期执行本脚本；执行后用户进度立即生效，无需重启服务；
--   3. 本脚本幂等，可重复执行；game_record 是事实源，重算结果覆盖旧快照属预期。
--
-- 回滚：无反向脚本（重算会覆盖旧值）。需要回滚时恢复执行前备份的 user_info 表。
-- 验证：脚本末尾的一致性查询应返回 0 行。
-- =============================================================================

USE typing_game_user;

START TRANSACTION;

-- 第一步：重算总场次、累计均值、峰值准确率与最佳积分
UPDATE user_info u
JOIN (
    SELECT user_id,
           COUNT(*)            AS game_num,
           ROUND(AVG(avg_speed), 2)    AS avg_speed,
           ROUND(AVG(avg_accuracy), 2) AS avg_accuracy,
           MAX(peak_accuracy)  AS peak_accuracy,
           MAX(total_score)    AS best_score
    FROM typing_game_game.game_record
    GROUP BY user_id
) g ON g.user_id = u.user_id
SET u.game_num      = g.game_num,
    u.avg_speed     = g.avg_speed,
    u.avg_accuracy  = g.avg_accuracy,
    u.peak_accuracy = g.peak_accuracy,
    u.best_score    = g.best_score,
    u.update_time   = NOW();

-- 第二步：用最高分那一局回填最好成绩细节；并列时取最早一局
UPDATE user_info u
JOIN (
    SELECT user_id, round_num, peak_speed, peak_accuracy
    FROM (
        SELECT user_id, round_num, peak_speed, peak_accuracy,
               ROW_NUMBER() OVER (PARTITION BY user_id ORDER BY total_score DESC, record_id ASC) AS rn
        FROM typing_game_game.game_record
    ) ranked
    WHERE ranked.rn = 1
) best ON best.user_id = u.user_id
SET u.best_round    = best.round_num,
    u.best_speed    = best.peak_speed,
    u.best_accuracy = best.peak_accuracy,
    u.update_time   = NOW();

-- 第三步（可选，默认注释）：没有任何对局却仍保留非零快照的账号清零。
-- 若业务希望保留历史账号的展示数据，不要执行；执行前确认这些账号确实没有对局。
-- UPDATE user_info u
-- LEFT JOIN (SELECT DISTINCT user_id FROM typing_game_game.game_record) g ON g.user_id = u.user_id
-- SET u.game_num = 0,
--     u.avg_speed = 0,
--     u.avg_accuracy = 0,
--     u.peak_accuracy = 0,
--     u.best_score = 0,
--     u.best_round = 0,
--     u.best_speed = 0,
--     u.best_accuracy = 0,
--     u.update_time = NOW()
-- WHERE g.user_id IS NULL
--   AND (COALESCE(u.game_num, 0) <> 0 OR COALESCE(u.best_score, 0) <> 0);

COMMIT;

-- 一致性校验：有对局的用户，快照必须与事实源重算结果完全一致；应返回 0 行
SELECT u.user_id,
       u.game_num,        g.game_num        AS expected_game_num,
       u.avg_speed,       g.avg_speed       AS expected_avg_speed,
       u.avg_accuracy,    g.avg_accuracy    AS expected_avg_accuracy,
       u.peak_accuracy,   g.peak_accuracy   AS expected_peak_accuracy,
       u.best_score,      g.best_score      AS expected_best_score
FROM typing_game_user.user_info u
JOIN (
    SELECT user_id,
           COUNT(*)                    AS game_num,
           ROUND(AVG(avg_speed), 2)    AS avg_speed,
           ROUND(AVG(avg_accuracy), 2) AS avg_accuracy,
           MAX(peak_accuracy)          AS peak_accuracy,
           MAX(total_score)            AS best_score
    FROM typing_game_game.game_record
    GROUP BY user_id
) g ON g.user_id = u.user_id
WHERE u.game_num      <> g.game_num
   OR u.avg_speed     <> g.avg_speed
   OR u.avg_accuracy  <> g.avg_accuracy
   OR u.peak_accuracy <> g.peak_accuracy
   OR u.best_score    <> g.best_score;
