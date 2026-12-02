# 打字训练游戏动态难度调节数学模型

生效实现是 `DifficultyEngine`（v2，对数几率调节器）。难度系数 `D` 跟踪准确率相对目标准确率的偏差，但两条性质是 v1 没有的：**目标附近有死区**，**调整幅度随误差按对数增长**。速度、峰值速度是可选的副信号，轮次和易错字符不再挤进同一个设定点。

v1（线性有界积分器）的问题是均衡难度不唯一：只要 `A = A*`，任何 `D` 都是不动点，玩家就停在「到达该准确率之前」的那个难度上，长期在目标附近来回抖。v2 把误差换算到对数几率空间，再按 `λ` 朝目标走一步，因此在目标附近有唯一指向。

**符号约定**：`clamp(x, lo, hi)` 把 `x` 夹到 `[lo, hi]` 区间，与代码里的 `clamp()` 同名；`round(x)` 四舍五入；`ln` 是自然对数；`σ` 是 logistic 函数 `σ(z) = 1 / (1 + e^(-z))`。希腊字母与代码字段一一对应：`ε = deadband`、`δ = step`、`κ = weakExposureGain`、`λ_up = lambdaUp`、`λ_down = lambdaDown`；下标边界 `D_min/D_max = minDifficulty/maxDifficulty`、`N_min/N_max = countMin/countMax`；权重 `w_A/w_S/w_H = weightAccuracy/weightNormalizedSpeed/weightHistorySpeed`。

## 1. 状态与一次更新

记本轮准确率 `A ∈ [0,1]`（大于 1 时先除以 100），当前速度 `v`，历史峰值 `v_h`，本轮敲击数 `n`，上一轮难度 `D_prev`。默认参数：

| 符号 | 默认 | 含义 |
| :--- | :--- | :--- |
| `A*` | 0.85 | 目标准确率 `targetAccuracy` |
| `k` | 6.0 | logistic 斜率 `logitSlope` |
| `ε` | 0.03 | 死区半宽 `deadband` |
| `λ_up` | 0.25 | 升难度步长系数 `lambdaUp` |
| `λ_down` | 0.5 | 降难度步长系数 `lambdaDown` |
| `δ` | 0.05 | 单步上限 `step` |
| `n_ref` | 20 | 低字数样本基准 `keystrokeReference` |
| `M_cold` | 2.0 | 冷启动步长倍率 `coldStartStepMultiplier` |
| `γ` | 0.05 | 时间衰减系数（每天）`timeDecayPerDay` |
| `f_decay` | 0.8 | 时间衰减下限 `timeDecayFloor` |
| `D` | [0.15, 0.95]，初始 0.30 | 难度系数 |
| `v_max` | 150 字符/分钟 | 速度归一化上界 |
| `v_ref` | 120 字符/分钟 | 速度设定点的参考速度 |
| `s` | 2.0 | 速度误差折算系数 `speedErrorScale` |
| `w_A, w_S, w_H` | 1, 0, 0 | 调节器权重，三者之和必须为 1 |

**对数几率**

```
logit(p) = ln( p / (1 - p) )
```

难度更新里，观测准确率先夹到 `[0.02, 0.98]` 再取 logit（logit 函数自身还有 `(10^-4, 1 - 10^-4)` 的兜底夹紧），避免 `p = 0` 或 `p = 1` 时发散。

**误差**。准确率项带死区：偏差不超过 `ε` 时记 0，单轮噪声不再推动难度。

```
e_A = w_A * ( logit(A) - logit(A*) )   当 |A - A*| > ε 且 w_A ≠ 0
e_A = 0                                否则（死区内或权重为 0）
```

速度项把 `(v/v_max - v_ref/v_max)` 乘以 `s` 折算到同一量级。默认 `w_S = w_H = 0`，两项完全不参与：

```
V  = min(1, v / v_max)
V* = v_ref / v_max = 0.8
e_S = w_S * s * (V - V*)
e_H = w_H * s * (H - V*)       其中 H = min(1, v_h / v_max)
```

缺失观测（`A`、`v`、`v_h` 为 null）一律记 0，不用 0 字符/分钟冒充观测。

**更新**

```
e = e_A + e_S + e_H

λ = λ_up    当 e > 0
λ = λ_down  当 e < 0
λ_eff = λ * min(1, n / n_ref)   当 n 已知（本轮敲击数），否则 λ_eff = λ

D_t = clamp( D_prev + clamp( λ_eff * e / k, -δ, +δ ),  D_min, D_max )
```

- `e = 0`（含死区内）时 `D_t = clamp(D_prev)`，难度原地不动。
- `A = 0.90`：`logit(0.90) - logit(0.85) = 0.4626`，`ΔD = 0.25 × 0.4626 / 6 ≈ 0.0193`（上调走 `λ_up`）。
- `A = 0.95`：差 `1.2094`，`ΔD = 0.25 × 1.2094 / 6 ≈ 0.0504`，被步长截成 `+0.05`。
- `A = 0.75`：差 `-0.636`，`ΔD = -0.053`，截成 `-0.05`。
- `A = 0.88` 与 `A = 0.82` 都落在 `±0.03` 死区里，`ΔD = 0`。
- 永远有 `|D_t - D_prev| ≤ δ`，且 `D` 留在 `[D_min, D_max]`。
- 低字数轮 `n < n_ref` 时 `λ` 等比缩小到 `n/n_ref`：几个字符的小样本准确率噪声大，走得越少越稳；`n` 未知（跨局入口或离线仿真）时按 1 处理，不缩放。
- 冷启动（`D_prev` 仍等于初始难度）时单步上限放大为 `δ * M_cold`，首次对局快速脱离默认难度；一旦难度离开初始值就恢复正常步长。

上调慢下调快（`λ_up < λ_down`）是有意的：对玩家来说，被逼太紧比练太松更难受，所以回退要快、推进要稳。

**跨局时间衰减**。跨局读取上次难度时，若距上次对局已过 `t` 天，先按时间衰减再进入积分：

```
D_start = D_last * max( f_decay,  1 - γ * t )
```

`γ = timeDecayPerDay`（默认 0.05），`f_decay = timeDecayFloor`（默认 0.8）。久未练习的玩家从更低难度热身，但最多回退 20%，不会跌穿地板。没有历史难度或没有最后对局时间时不做衰减。

## 2. 目标难度与能力估计

把一轮观测代入 `e` 的根，得到「若玩家稳定在当前准确率，难度应收敛到哪」：

```
D* = D + ( logit(A) - logit(A*) ) / k
```

它只用于观测：写入轮次快照的 `targetDifficulty`、以及管理台模拟器，不参与积分。积分器一次只朝 `D*` 走 `λ`，所以不会因为单轮爆冷而跳变。

由 logistic 响应模型 `A = σ( k * (θ - D) )` 反推「打出目标准确率所需的能力」：

```
θ = D + logit(A*) / k
```

这是「在该难度下刚好打出目标准确率所需的能力」，即目标准确率对应的能力门槛，不是玩家实际能力（实际能力要用观测 `A` 估计为 `D + logit(A) / k`）。给定这个 `θ`，模型预测任意难度下的准确率：

```
Â = σ( k * (θ - D) )
```

在当前难度 `D` 处，`Â` 恰为 `A*`。管理台用它模拟调参效果。

## 3. 输出映射

先把难度归一化到速度和词长的配置区间：

```
u = clamp( (D - D_min) / (D_max - D_min),  0, 1 )
```

怪物速度和平均词长铺满配置边界。`speedSpan` 大于 1 时按满覆盖处理，默认 1。

```
V = v_min + min(1, speedSpan) * u * (v_max - v_min)
L = round( L_min + u * (L_max - L_min) )
```

默认边界 `[0.8, 3.0]` 与 `[1, 15]` 时，`D = 0.15` 给出 `V = 0.8, L = 1`，`D = 0.95` 给出 `V = 3.0, L = 15`，`D = 0.30` 给出 `u = 0.1875`，`V ≈ 1.21`，`L = 4`。

怪物数量把轮次留在积分器外面，并且乘上 `u`。贴在难度下界的玩家不会因为轮次变多而增加怪物：

```
R(K) = min( 1,  log(K + 1) / log(32) )
N    = clamp( round( 3 + 16*u + 6*u*R(K) ),  N_min, N_max )
```

| `D` | `K` | `N` |
| ---: | ---: | ---: |
| 0.15 | 任意 | 3 |
| 0.30 | 1 | 6 |
| 0.95 | 31 | 25 |

类型占比用 `100*u` 走完配置斜率，四舍五入，和为 100。默认从 `u = 0` 的普通 80 / 攻击 5 / 回避 8 / 智慧 7，到 `u = 1` 的 35 / 20 / 20 / 25。

## 4. 易错字符

易错字符只提高出字权重，不降低难度。弱项比例与强化系数：

```
ρ = clamp( w / 10,  0, 1 )
m = 1 + κ * ρ       （κ = weakExposureGain，默认 1）
```

比例夹到 `[0, 1]`：`w = 0` 时 `ρ = 0`、`m = 1`（无易错字符不加权）；`w = 1` 时 `ρ = 0.1`、`m = 1.1`，只有一两个易错字符也能温和加权；`w ≥ 10` 时 `ρ = 1`、`m = 2`，满比例不再放大。词池按这个倍率抽样，词库词条权重乘 `m` 后四舍五入，且至少为 1，避免小权重词条被抹掉。无尽模式的遗传路径另外把易错字符写入定向变异。

v1 用 `weightComposure` 兼任「易错字符增益」，语义被复用；v2 单独取出 `weakExposureGain`，`weightComposure` 回到保留字段。

## 5. 一轮只积分一次

1. 首轮出牌读取玩家上次难度或初始值 0.30，不再用历史准确率预推一步。
2. 本轮结算调用一次 `nextDifficulty`，写入 `difficulty_after`。
3. 下一轮出牌直接投影这个 `difficulty_after`，不再积分。
4. 整局结束时，若最后一轮已有 `difficulty_after`，把它记为玩家上次难度。没有轮次结算的旧上传才按整局准确率积分一次，速度缺失按「无观测」处理。

因此玩家看到的难度每轮最多变化 `δ`（冷启动期间为 `δ * M_cold`）。

## 6. 代码

- `com.typinggame.game.rule.DifficultyEngine`：`nextDifficulty`（唯一的难度更新）、`targetDifficulty`、`thetaAccuracy`、`predictedAccuracy`
- `com.typinggame.game.rule.DifficultyRule`：缺省参数与配置字段
- `com.typinggame.game.rule.RuleValidator`：校验 `logitSlope∈[1,20]`、`deadband∈[0,0.1]`、`keystrokeReference>0`、`coldStartStepMultiplier∈[1,5]`、`timeDecayPerDay/timeDecayFloor∈[0,1]`、`lambdaUp/lambdaDown∈(0,1]`、`step∈(0,0.2]`、`speedErrorScale∈[0,10]`
- `com.typinggame.game.service.rule.RuleConfigService`：把新字段写进 `rule_config.config_json`
- `GameRoundServiceImpl.completeRound`：唯一的轮内积分，管理端「重新调整」会走同一条 `nextDifficulty`
- `GameConfigServiceImpl.getNextRound`：只投影已结算难度
- `GameRecordPostProcessServiceImpl`：优先沿用最后一轮的 `difficulty_after`
- 初始化脚本 `typingGame/DB/typing_word_game.sql` 里 `game_rule_config` 的种子行**尚未包含** v2 新增的 4 个字段（`keystrokeReference`/`coldStartStepMultiplier`/`timeDecayPerDay`/`timeDecayFloor`），当前由 `DifficultyRule` 的 Java 默认值兜底
- 管理端「准确率、速度偏差、峰值偏差」三项之和必须为 1。易错强化系数 `weakExposureGain` 单独取值，不参与这个和。
