# 统计指标字典（唯一事实源）

> 状态：现状（2026-12-10）
> 适用：`game-core-svc`、`user-svc`、`ai-svc`、`admin-svc` 与前端统计页。
> 目的：同一个指标名称在全系统只有一个含义、一套公式、一个事实源；新增指标必须先登记到本文。

---

## 1. 事实源与派生关系

| 层级 | 存储 / 接口 | 归属服务 | 说明 |
|------|-------------|----------|------|
| 原始事实 | `game_records`（`GameRecord`） | `game-core-svc` | 每局上传的原始统计，所有派生数据的唯一来源 |
| 原始事实 | `monsters` / `key_confusions` | `game-core-svc` | 单局怪物与「本该打 A 却打成 B」的混淆对 |
| 派生 | `character_stats` | `game-core-svc` | 按字符累计的尝试 / 正确 / 错误，供弱项与建议 |
| 派生 | `leaderboard_entry` | `game-core-svc` | 每个用户每个模式保留「最高分那一局」的快照 |
| 派生 | `user_daily_stats` | `user-svc` | 按自然日聚合，供趋势与运营分析 |
| 派生 | `user_info` | `user-svc` | 用户进度快照：总场次、最佳成绩、累计均值、峰值 |
| 只读聚合 | `/api/v1/stats/**` | `game-core-svc` | 行为分析、趋势、建议、周对比，均实时读 `game_records` |
| 只读聚合 | `/api/v1/internal/**` | `game-core-svc` / `user-svc` | AI、管理端跨服务读取，禁止直连他库 |

**规则**：除 `game_records` 外，其余都是可重算的派生缓存。派生值之间不一致时，以 `game_records` 重算结果为准；派生表只做加速与查询便利。

---

## 2. 单位与命名约定

| 约定 | 说明 |
|------|------|
| 速度 | 字符 / 分钟（`chars/min`），字段名 `*Speed`，保留 1 位小数展示 |
| 准确率 | 百分比 `0–100`（`avgAccuracy`、`peakAccuracy`、`averageAccuracy`），保留 1 位小数展示 |
| 准确率比率 | `0–1`（`accuracyRatio`），仅用于难度引擎输入；`accuracyRatio = avgAccuracy / 100` |
| 时长 | 上传字段 `gameDuration` 为秒；`gameDurationMs` 为毫秒（优先使用） |
| 错误数 | 单局错误数 = `totalChars - correctChars`（字符级差）；字符错误次数 = 该字符失败尝试次数，两者不可混用 |
| 时间 | 业务「今天」按服务本地时区 `ZoneId.systemDefault()` 划分自然日 |

难度引擎对 `accuracy` 入参做了兜底：`> 1` 时按百分比除以 100（`DifficultyEngine.normalizeAccuracy`），因此调用方可以传 0–1 或 0–100，但**新代码应传 `accuracyRatio`**。

---

## 3. 指标定义

### 3.1 单局指标（事实层）

| 指标 | 定义 | 单位 | 来源 |
|------|------|------|------|
| 总字符数 `totalChars` | 本局输入字符总数 | 个 | 前端上传，`game_records` |
| 正确字符数 `correctChars` | 本局首次输入即正确的字符数 | 个 | 前端上传 |
| 单局错误数 `errorCount` | `totalChars - correctChars`（下限 0） | 次 | 计算值 |
| 平均速度 `avgSpeed` | 本局有效输入时长内的平均速度 | 字符/分 | 前端上传 |
| 峰值速度 `peakSpeed` | 本局瞬时速度峰值 | 字符/分 | 前端上传 |
| 平均准确率 `avgAccuracy` | 本局字符准确率 | % | 前端上传，校验 ≤ 100 |
| 峰值准确率 `peakAccuracy` | 本局分段准确率峰值 | % | 前端上传，校验 ≤ 100 |
| 准确率比率 `accuracyRatio` | `avgAccuracy / 100`，难度引擎输入 | 0–1 | 上传缺省时由 `avgAccuracy` 换算 |

### 3.2 字符级指标（派生）

| 指标 | 定义 | 单位 | 说明 |
|------|------|------|------|
| `totalAttempts` | 该字符累计尝试次数 | 次 | 每次上传的字符更新累加 1 |
| `correctAttempts` | 该字符累计正确次数 | 次 | |
| `errorCount` | 该字符累计失败次数 | 次 | 与单局错误数概念不同 |
| `averageAccuracy` | `correctAttempts / totalAttempts × 100` | % | 保留 4 位比率后转百分比 |
| `recentAccuracy` | 预留「最近 N 次」字段 | % | **当前实现等于 `averageAccuracy`**，尚未做滑动窗口 |

### 3.3 日 / 周期指标（派生）

| 指标 | 定义 | 窗口 | 来源 |
|------|------|------|------|
| 当日场次 `gameCount` | 当日完成对局数 | 自然日 | `user_daily_stats` |
| 当日总分 `totalScore` | 当日所有对局积分之和 | 自然日 | 同上 |
| 当日累计字符 | `totalChars` / `correctChars` 当日求和 | 自然日 | 同上 |
| 当日平均速度 | 按当日场次加权的各局 `avgSpeed` 均值 | 自然日 | 增量维护 |
| 当日平均准确率 | 按当日场次加权的各局 `avgAccuracy` 均值 | 自然日 | 增量维护 |
| 当日峰值 | 当日 `peakSpeed` / `peakAccuracy` 的最大值 | 自然日 | 增量维护 |
| 周期平均速度 / 准确率 | 周期内各日按 `gameCount` 加权 | 周/月/年 | `getDailyStatsSummary` |

### 3.4 用户进度快照（`user_info`）

| 指标 | 定义 | 更新规则 |
|------|------|----------|
| `gameNum` | 历史总场次 | 每局 +1 |
| `bestScore` / `bestRound` | 历史最高分及其轮次 | 仅当本局分数更高时更新 |
| `bestSpeed` / `bestAccuracy` | 最高分那一局的峰值速度 / 峰值准确率 | 随最高分更新 |
| `avgSpeed` / `avgAccuracy` | **历史全量按场次加权平均** | 每局按 `(旧均值×旧场次 + 本局值) / 新场次` 累计 |
| `peakAccuracy` | 历史峰值准确率（单调不减） | 每局取 `max(旧值, 本局峰值)` |

### 3.5 排行与聚合查询

| 指标 | 定义 | 说明 |
|------|------|------|
| 排行榜条目 | 每个用户每个模式「最高分那一局」的速度与准确率快照 | 新低分不更新条目 |
| 行为分析均值 | 最近 500 局各局 `avgSpeed` / `avgAccuracy` 的算术平均 | `StatsServiceImpl.analyzeTypingBehavior` |
| 趋势点 | 日 / 周 / 月分组内各局 `avg*` 的算术平均，`peak*` 取最大 | `StatsServiceImpl.buildTrendFromRecords` |
| 逐局趋势 | 每局原始 `avg*` / `peak*` / 错误数 | `getRoundTrend` |
| AI 近期均值 | 最近 20 局 `avg*` 的算术平均 | `AiServiceImpl.getTrainingSummary` |
| 周错误对比 | 最近 7 天与前 7 天单局错误数之和的差值与变化率 | `getErrorComparison` |
| 跨周期对比 | 本周=近 7 天、本月=近 30 天；上一周期为紧邻等长窗口。场次/均速/准确率/错字/最佳积分按同一口径聚合，delta = 本期 - 上期 | `getPeriodComparison` |
| 专项训练包 | 依据最近 20 局平均准确率/速度与易错字符前 5：准确率 <92% 为准确率包，否则速度 <180 字符/分为速度包，其余为稳定性包；无近期对局时为起步包。固定 3 节共 11 局，目标准确率 = 近期准确率 + 1/+2（上限 99） | `getTrainingPack` |

### 3.6 训练目标指标（派生，`training_goal`）

| 指标 | 定义 | 窗口 | 来源 |
|------|------|------|------|
| 目标对局数 `targetGames` | 用户为当前周期设定的对局数目标（1–1000） | 自然周（周一至周日）/ 自然月 | `training_goal` |
| 目标准确率 `targetAccuracy` | 可选，百分比 `0–100`；未设置时不做准确率判定 | 同上 | `training_goal` |
| 已完成对局 `gamesDone` | 周期内 `user_daily_stats.gameCount` 之和（只统计到今天） | 同上 | 实时聚合 |
| 周期平均准确率 `accuracy` | 周期内各日 `avgAccuracy` 按 `gameCount` 加权；无对局时为 `null` | 同上 | 实时聚合 |
| 对局进度 `gamesProgressPercent` | `min(100, floor(gamesDone / targetGames × 100))` | 同上 | 计算值 |
| 目标达成 `achieved` | 对局数达标，且（未设准确率目标或周期准确率 ≥ 目标） | 同上 | 计算值 |

**规则**：目标进度不单独落库，读取时按日统计实时聚合，保证与 `getDailyStatsSummary` 同一口径；一个用户同时只保留一条 `ACTIVE` 目标，切换周期会归档旧目标。

---

## 4. 时间窗口

| 范围 | 定义 |
|------|------|
| `3days` | 含今天在内的最近 3 个自然日 |
| `week`（默认） | 含今天在内的最近 7 个自然日 |
| `month` | 最近 30 个自然日；趋势按自然周（周一）分组 |
| `year` / `all` | 最近 365 个自然日；趋势按自然月分组 |
| 日报周期汇总 | `week` = 今天往前 1 周；`month` = 往前 1 月；`year` = 往前 1 年（`LocalDate.minus*`） |
| 周对比 | 本周 = 今天及之前 6 天；上周 = 再往前 7 天 |

**规则**：接口文档与页面文案必须写明窗口（如「最近 7 天」「最近 20 局」），不得只写「平均」。

---

## 5. 一致性规则

1. **一个指标一个名字**：跨服务 DTO 沿用 `avgSpeed` / `avgAccuracy` / `peakAccuracy` / `accuracyRatio` / `errorCount`，不得另造 `averageScoreRate` 等同义词。
2. **聚合只在一处实现**：日聚合在 `user-svc.upsertDailyStats`，周期聚合在 `getDailyStatsSummary`，实时聚合在 `game-core.StatsServiceImpl`，训练目标进度在 `user-svc.TrainingGoalServiceImpl`；前端只展示，不二次求平均。
3. **加权口径**：凡「日均 / 多日平均」必须按 `gameCount` 加权，禁止对日均值再取简单平均。
4. **跨服务只读**：AI、管理端通过 `/api/v1/internal/**` 读取，不得在本地建同表仓储或重复写统计。
5. **新增指标**：先在本文件登记「定义、单位、窗口、事实源、消费方」，再改代码与接口文档。

---

## 6. 已知差异与待办

| 项 | 现状 | 影响 | 后续 |
|----|------|------|------|
| `recentAccuracy` | 等于累计准确率，未做滑动窗口 | 字段名有误导，但无展示消费 | 做滑动窗口或移除字段（阶段 B） |
| 排行榜快照 | 展示的是「最高分那一局」而非均值 | 用户可能误读为平均 | 前端文案标注「最高分对局」 |
| AI 窗口 | 最近 20 局 | 与行为分析最近 500 局、个人全量均值窗口不同 | 文案与文档统一写明窗口 |
| 字符错误数 vs 单局错误数 | 两套概念 | 管理端混看易误解 | 字典已区分命名，后续补字段注释 |
| 历史派生数据 | 修复前写入的 `user_info.avg_*` 是「最近一局」值 | 老账号均值需要重算才准确 | 已提供一次性重算脚本 `typingGame/deploy/migrations/005-recompute-user-summary.sql`（备份后执行、幂等、附一致性校验） |

---

## 7. 关联代码与文档

- `typingGame/game-core-svc/.../record/service/impl/GameRecordServiceImpl.java`：单局入库、`accuracyRatio` 换算、排行榜与用户快照同步
- `typingGame/game-core-svc/.../stats/service/impl/StatsServiceImpl.java`：行为分析、趋势、周对比
- `typingGame/game-core-svc/.../record/service/impl/GameRecordPostProcessServiceImpl.java`：日统计上报、难度更新
- `typingGame/user-svc/.../service/impl/InternalUserServiceImpl.java`：日聚合、用户快照
- `typingGame/user-svc/.../service/impl/UserServiceImpl.java`：周期汇总
- `typingGame/user-svc/.../service/impl/TrainingGoalServiceImpl.java`：训练目标进度聚合（目标表 `training_goal`）
- `typingGame/ai-svc/.../service/impl/AiServiceImpl.java`：AI 近期均值
- `app-64/src/services/stats.ts`、`app-64/src/utils/trendData.ts`：前端只做字段透传与格式化
