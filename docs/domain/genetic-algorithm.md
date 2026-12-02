# 遗传进化算法与谱系记录

> 状态：**现状**（对应 `GeneticEngine` v2 行为）。
> 本文只描述当前代码里真实存在的逻辑与落库字段；旧的 `EvolutionServiceImpl`
> （`selectParents` / `recombineAndMutate`）已删除，历史文档不要照抄。

## 一、解决什么问题

难度模型决定一局「有多难」（速度、数量、长度、怪物类型占比），遗传算法决定「练什么」：
把历史中打得最吃力（适应度最高）的字符串当父本，交叉、变异出下一批目标字符。

进化分两层，记录深度不同：

| 层级 | 触发时机 | 父本来源 | 谱系是否落库 |
| :--- | :--- | :--- | :--- |
| 局内跨轮 | 生成下一轮怪物时 | 上一个轮次的 `monster_attempt` | **是**，`monster_parent_relation` |
| 跨局 | 新一局开始生成词源时 | `string_parents` 指向的历史 `monster_data` | 否，只保留父本指针 |

## 二、代码结构

| 位置 | 职责 |
| :--- | :--- |
| `game-core-svc/.../domain/game/service/rule/GeneticEngine.java` | 纯函数引擎：交叉、变异、锦标赛、精英保留、长度归一、版本常量 |
| `.../rule/GeneticRule.java` | 可配置参数：父本上限、变异率、交叉方式、精英比例、锦标赛规模、适应度权重 |
| `.../rule/RuleValidator.java` | 参数校验（变异率 ∈ [0,1]、精英比例 ∈ [0,0.5]、锦标赛 ∈ [1,10] 等） |
| `.../rule/RuleConfigProvider.java` | 读取 `game_rule_config` 中 `rule_key='genetic'` 的 active 行，缺字段取 Java 默认值 |
| `.../service/impl/GameConfigServiceImpl.java#buildGeneticMonsters` | **局内**进化：用上一轮 `monster_attempt` 生成下一轮目标 |
| `.../service/word/EndlessAdaptiveWordSourceStrategy.java` | **跨局**进化：用 `string_parents` 中的历史字符串生成新词 |
| `.../service/impl/GameRoundServiceImpl.java#saveParentRelations` | 校验父本并写入 `monster_parent_relation` |
| `.../record/service/impl/GameRecordPostProcessServiceImpl.java#updateStringParents` | 一局结束挑选父本，写 `monster_data.is_parent` 与 `string_parents` |

数据流：

```
本局结算
  ├─ monster_attempt 写入 target_str / fitness / generation
  ├─ 局内进化：按 fitness 选父本 → 交叉 → 变异 → 下一轮怪物（谱系写 monster_parent_relation）
  └─ 一局结束：按 score/survival_time 选父本 → string_parents（monster_data.id 列表）
                                                    │
新一局开局 ── 读 string_parents → 历史 target_str ── 跨局进化 ── 首轮词
```

## 三、基因表示

- **基因位 = 字符串的每个字符位置**，个体 = 一个怪物的 `targetStr`。
- 子代长度恒等于目标长度，逐位从父本取值，越界回绕（`charAt(index % length)`）。
  v1「把自己第 0 位重复补齐」的写法已删除，避免把同一个错字放大成整段。
- 交叉、变异、长度归一见 `GeneticEngine.crossover` / `mutate` / `fit`。

## 四、算法

### 4.1 父本选择

- **局内**：`monster_attempt` 按 `fitness` 降序取前 `inRoundParentLimit`（默认 10）个；
  子代通过**锦标赛**（默认 `tournamentSize=3`）随机抽候选取最优。
  同一子代若两次抽到同一父本，顺延取池中下一个作为父本 B。
- **跨局**：`string_parents.str_parents` 按 `crossRoundParentLimit`（默认 8）截断。
  这层只有顺序、没有局内适应度，因此固定 `eliteRatio=0`、`tournamentSize=1`，
  等价于在父本池中均匀随机取两个。

### 4.2 交叉

`GeneticEngine.crossover(first, second, length, mode, random)`，由 `GeneticRule.crossover` 决定：

| 模式 | 行为 |
| :--- | :--- |
| `SINGLE_POINT` | `[0,length]` 随机切一刀，前段取 A、后段取 B |
| `TWO_POINT` | 随机切两刀，`[0,a)` 取 A、`[a,b)` 取 B、`[b,length)` 取 A（默认） |
| `UNIFORM` | 每个位置独立随机决定取 A 或 B |

### 4.3 变异

`GeneticEngine.mutate(...)` 以 `mutationRate` 概率改**一个**位置，替换字符优先级：

1. **混淆对**：该字符有「本该输入 → 实际打成」的记录时，直接换成混淆字符；
2. **弱项字符**：`character_stats` 中错误较多的字符，经 `WordSourceContext.focusChars` 传入；
3. **字母表兜底**：`a-z0-9` 随机换一个，且不等于原字符。

混淆对由 `KeyConfusionService.getConfusionMap(userId, 20, 3)` 提供：最强 20 组、
每组最多 3 个替代字符；局内与跨局共用同一份映射。结算上报链路见
`api/frontend-backend-integration.md` 与 `key_confusion` 表。

### 4.4 精英与去重

```
eliteCount = round(eliteRatio × count)          // 默认 0.1 × 数量
循环：锦标赛选 A、B → 交叉 → 变异 → 去重
上限：max(16, count × 12) 次，凑不满由调用方用字符池补齐
```

- 精英按适应度原样保留（截断到目标长度），避免每代拆掉最优解；
- 子代用 `LinkedHashSet` 去重，同一批不会出现完全相同的目标。

### 4.5 可复现

随机源由调用方注入，所有调用点使用确定性种子：

| 调用点 | 种子 |
| :--- | :--- |
| 局内 | `Objects.hash("in-round-genetic", roundNum, 父本 attemptId 列表)` |
| 跨局 | `Objects.hash(userId, 父本字符串列表, count, length)` |
| 跨局兜底 | `Objects.hash("cross-round-fallback", 父本列表, count, length)` |

同一份历史 + 同一份规则配置 → 同一批目标字符，可完整重放一局。

## 五、记录与存储

### 5.1 表与字段

| 表 | 关键字段 | 作用 |
| :--- | :--- | :--- |
| `monster_attempt` | `target_str`、`fitness`、`generation` | 单轮怪物结果；适应度是局内父本排序依据 |
| `monster_parent_relation` | `child_attempt_id`、`parent_a_attempt_id`、`parent_b_attempt_id`、`crossover_point`、`mutation_rate`、`mutation_positions`、`mutation_chars`、`generation`、`algorithm_version` | **遗传谱系**（仅局内） |
| `monster_data` | `target_str`、`is_parent`、`generation`、`score`、`survival_time`、`plan_version` | 历史怪物档案，跨局父本筛选依据 |
| `string_parents` | `user_id`（唯一）、`str_parents` | 每用户一条，存 `monster_data.monster_id` 的**逗号分隔**列表，整局覆盖 |
| `game_round.plan_payload` | JSON 数组 | RoundPlan 快照，保存下发时的 `MonsterDataDTO` 全量字段（含父本 ID 与变异详情） |

上述表的建表语句在 `game-core-svc/src/main/resources/db/migration/V1__init.sql`
（`string_parents`、`monster_attempt`、`monster_parent_relation`、`monster_data`）。
`typingGame/DB/typing_word_game.sql` 仅为单文件基线，以 Flyway 脚本为准。

### 5.2 写入时机

| 时机 | 写入内容 |
| :--- | :--- |
| 下一轮计划生成 | `game_round.plan_payload` 记录子代的目标、`generation`、父本尝试 ID、交叉点、变异率/位置/字符 |
| 轮次结算 | `monster_attempt` 写入实际表现与 `fitness`（`calculateFitness`），再写 `monster_parent_relation` |
| 一局结束 | 按 `score` 降序、`survival_time` 降序取前 N 个怪物：`monster_data.is_parent=1`，并覆盖写 `string_parents.str_parents` |

### 5.3 字段语义

- `generation`：局内子代 = `max(父A代数, 父B代数) + 1`；无父本的基础怪物为 0。
- `crossover_point`：**当前记录的是 `min(目标长度, 父本A长度)`，不是实际随机切点**；
  按 `TWO_POINT` / `UNIFORM` 生成时该值与真实切分位置不一致（见「已知缺口」）。
- `mutation_positions`：逗号分隔的字符下标；`mutation_chars`：变异后的字符直接拼接。
  本轮未发生变异时两者为空串。
- `algorithm_version`：统一取 `GeneticEngine.ALGORITHM_VERSION`，当前为 `v2`。
- `fitness`：只在局内产生；跨局父本按 `score` / `survival_time` 排序，不参与锦标赛。

## 六、适应度口径

`monster_attempt.fitness` 由结算侧计算（`GameRoundServiceImpl#calculateFitness`）：

```
fitness = verifiedScore × fitnessScoreWeight
        + accuracy × fitnessAccuracyWeight
        − errorCount × fitnessErrorPenalty
        （下限 0）
```

默认权重 1 / 100 / 2，其中 `accuracy` 为 0–1 的比例值（0.85 → 贡献 85 分），
`verifiedScore` 是服务端核验后的得分。遗传引擎只消费 `fitness`，不重新定义口径。

## 七、配置项

`GeneticRule` 存于 `game_rule_config` 的 active 行（`rule_key='genetic'`），
管理台「遗传规则」支持草稿 / 发布；发布后新 active 版本才生效。

| 字段 | 默认 | 校验范围 | 说明 |
| :--- | :--- | :--- | :--- |
| `inRoundParentLimit` | 10 | ≥1 | 局内父本上限 |
| `crossRoundParentLimit` | 8 | ≥1 | 跨局父本上限 |
| `inRoundMutationRate` | 0.15 | [0,1] | 局内变异概率 |
| `crossRoundMutationRate` | 0.25 | [0,1] | 跨局变异概率 |
| `crossover` | `TWO_POINT` | 三选一 | 交叉方式 |
| `eliteRatio` | 0.1 | [0,0.5] | 精英保留比例 |
| `tournamentSize` | 3 | [1,10] | 锦标赛规模 |
| `preferWeakChars` | true | — | 变异是否优先弱项字符 |
| `fitnessScoreWeight` / `fitnessAccuracyWeight` / `fitnessErrorPenalty` | 1 / 100 / 2 | — | 适应度权重 |

## 八、各模式差异

| 项目 | 无尽适应 `ENDLESS_ADAPT` | 词源界定 `DICTIONARY` | 限时冲刺 `LIMIT_TIME` |
| :--- | :--- | :--- | :--- |
| 词源 | 父本 + 字符池进化 | 外部词库 | 无词库同无尽，有词库同词源 |
| 跨局父本 | 使用并写回 | 不使用 | 视是否传词库而定 |
| 局内进化 | 使用 | 使用 | 使用 |
| 弱项加权 | 是 | 是（补词时） | 同无尽 |

## 九、与难度模型的分工

| 阶段 | 难度模型（见 [math-model.md](math-model.md)） | 遗传算法 |
| :--- | :--- | :--- |
| 开局 | 给出 D₀ → 速度/数量/长度/类型占比 | 用历史父本生成首轮词 |
| 轮中 | 不影响 | 不影响 |
| 回合结算 | 更新 Dₜ | 计算 `fitness`，供下一轮选父本 |
| 下一轮 | Dₜ → 新的速度/数量/长度 | 用本轮 `monster_attempt` 进化出目标字符 |
| 本局结束 | 更新用户模型参数 | 无尽模式写 `string_parents` |

一句话：**难度决定「多难」，遗传决定「练什么」**，两者在 `GameConfigServiceImpl` 汇合。

## 十、测试

`game-core-svc/src/test/java/com/typinggame/game/domain/game/service/rule/GeneticEngineTest.java` 覆盖：

- 三种交叉模式在任意目标长度下都返回严格等长子代；
- 双点交叉确实同时使用两个父本；
- 有混淆对时只替换为混淆字符，无混淆对时替换结果分散；
- 同种子两次进化结果完全一致；
- 精英保留生效、子代去重；
- 变异率为 0 时文本不变，v1 兼容入口仍可用。

```bash
cd typingGame
mvn -o -pl game-core-svc -am test -Dtest='GeneticEngineTest+RuleEngineTest' -Dsurefire.failIfNoSpecifiedTests=false
```

## 十一、已知缺口

1. **跨局谱系不可追溯**：跨局子代不写 `monster_parent_relation`，也不递增 `generation`；
   只能通过 `string_parents` 知道「上一局哪些字符串被选为父本」。
2. **`crossover_point` 语义不精确**：记录的是父本 A 长度截断值，非实际切点；
   若需精确回放双点/均匀交叉，需让 `GeneticEngine.crossover` 回传切点。
3. **适应度只用于局内**：跨局父本无 fitness，无法做跨局锦标赛；若要支持，
   需把 `string_parents` 升级为带分数与代数的父本表。
4. **精英只在单次调用内保留**：两次 `evolve` 之间没有代际记忆，
   代际仅体现在 `monster_data.generation` / `monster_parent_relation.generation`。
