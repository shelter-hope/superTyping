# 视觉系统 v2 · 纸与墨

> 打字是排版的一种。所以整个产品按「铅字与校样」的语汇来设计：纸面、发丝线、衬线字、朱红批注；
> 进到对局，纸反过来变成墨——同一套字号与线宽，只换底色。

## 两个域

| 域 | 用在哪 | 底色 | 文字 | 点缀 |
| --- | --- | --- | --- | --- |
| 纸面（默认） | 首页、配置、档案、词库、实验室、排行、设置、结果页、管理台 | `--background` 纸白 | `--foreground` 墨黑 | `--accent` 朱红 |
| 墨色（`.dark` 作用域） | 对局页（`/game`） | `--background` 墨黑 | `--foreground` 米白 | `--accent` 提亮的朱红 |

切域只需要在容器上加 `className="dark"`（`GamePage` 就是这样做的），页头与页脚不需要跟着变——它们本来就落在纸面上。
聊天页虽然是沉浸式（无页脚），但仍留在纸面：连续阅读长文本时，纸比墨舒服。

## 色板

纸面（`src/index.css` 的 `:root`，HSL 三元组，供 Tailwind 的 `hsl(var(--x))` 使用）：

```
background 44 41% 95%     纸       foreground 43 19% 7%    墨
card       42 38% 91%     纸上更浅的纸 panel→card
muted      42 24% 89%     hover    muted-foreground 40 11% 37%  灰字（正文用这个，别用 /60）
accent     6 66% 49%      朱红     chart-3 168 32% 26%  胭脂（回避）
border     42 23% 81%     发丝线   chart-4 42 55% 40%  赭石（智慧）
chart-1    43 19% 7%      墨       chart-2 6 66% 49%    朱红
```

墨色（`.dark`）：`background 40 6% 6%`、`foreground 40 22% 90%`、`card 40 6% 9%`、
`muted-foreground 40 9% 58%`、`accent 6 72% 58%`、`border 40 7% 19%`。

## 字体

三族变量在 `@theme inline` 里注册，Tailwind 用 `font-serif / font-sans / font-mono`：

- **衬线**（`--font-serif`，默认标题/数字/怪字）：`Noto Serif SC`（@fontsource 子集，按 unicode-range 分片，首屏只拉需要的片）
- **无衬线**（正文、按钮、表单）：`Inter` + 系统中文字体
- **等宽**（英文标签、数据、键盘）：`JetBrains Mono`

三者都是本地依赖（`@fontsource/*`），离线可用，不依赖 Google Fonts CDN。

## 排版规则

1. 层级用**字号 + 衬线/无衬线对比**，不靠阴影、渐变、发光。
2. 英文小标一律 `.label-mono`（11px、字距 0.22em、大写）；它前面常配 `.status-light`（朱红小圆点）。
3. 分隔用 **1px 发丝线**（`border-border`、`divide-y divide-border`），不用卡片阴影。
4. 圆角几乎为零（`--radius: 0.125rem`）；卡片是「纸上的一块区域」，不是「浮起的玻璃」。
5. 数字统一 `.font-serif .tabular`，可带小号单位（`<span className="text-sm">cpm</span>`）。
6. 强调只有两种：**朱红**、**加粗**。不要第三种颜色来说同一件事。
7. 引文/说明用 `.pull-quote`（左侧 2px 朱红竖线）。

## 文案规范（2026-12）

适用全部前端应用（含管理台与远程应用壳层）。文案属于产品界面的一部分，新增或修改文案按本节执行，评审时与视觉一并检查。

### 术语与命名

| 概念 | 统一写法 | 不要使用 |
| --- | --- | --- |
| 产品名 | 键域（KeyDom） | 打字进化游戏、superTyping（仅工程名，可作副标题/法务说明） |
| 一局训练 | 对局 | 局、盘、场次（统计口径字段除外） |
| 一局结束页 | 结算 | 结果、成绩页 |
| 训练对象 | 怪物 | 敌人、靶子 |
| 错误输入 | 错字 | 错误、失误（描述统计时用「错误」） |
| 速度指标 | 速度（cpm） | 手速、打字速度（首次出现可用「速度（字符/分钟）」） |
| 正确率 | 准确率 | 正确率、命中率 |
| 词库 | 词库 | 词包、题库 |
| 组合练习 | 专项训练 | 训练包、课程 |
| 应用壳 | 工作台 | 平台、门户 |

一个概念只用一个词；同一句话里不混用同义词。

### 语气与人称

- 面向用户统一用「你」，不用「您」；不用「亲」「小伙伴」等运营腔。
- 陈述事实、给出下一步，少用感叹号与夸张形容词。
- 破坏性操作说清后果与对象，例如「删除词库「办公常用」？删除后不可恢复。」
- 不把内部实现暴露给用户：不出现 SQL、堆栈、类名、服务名、状态码（400/500）与英文异常原文。

### 句式模板

| 场景 | 模板 | 示例 |
| --- | --- | --- |
| 加载 | 加载中 | 加载中 · LOADING（等宽小标可保留英文副标） |
| 空态（表格/列表） | 暂无数据 | 暂无数据 |
| 空态（页面） | 还没有{对象} + 下一步动作 | 还没有保存过实验。在实验台点「保存本次实验」。 |
| 失败提示 | 标题：{动作}失败；说明：{原因}，请稍后重试 | 保存失败 / 网络异常，请稍后重试 |
| 无权限 | 没有权限执行此操作 | — |
| 未登录 | 登录已过期，请重新登录 | — |
| 成功提示 | {动作}成功，必要时补充结果 | 已保存 / 已发布 v1.4.0 |

固定用词：「请稍后重试」（不写「请稍后再试」）、「加载」（不写「载入」）、「删除」（不写「移除」，代码注释除外）。

### 标点与格式

- 中文文案使用全角标点；中英文之间不加空格，数字与单位之间按视觉稿（如 `58 cpm`）。
- 按钮、标签、标题、空态短句不加句号；成段说明使用完整句子并以句号结束。
- 按钮优先「动词 + 对象」或 2–4 字动词：保存、取消、删除、发布、重试、导出。
- 计数与单位复用 `.font-serif .tabular`，文案只写单位（`cpm`、`%`、`局`）。

### 集中位置

- 通用错误兜底与三态文案在 `src/components/common/PageState.tsx`（`LoadingState` / `EmptyState` / `ErrorState`）。
- HTTP 状态码兜底文案在 `src/db/client.ts`，不要在页面重复维护一份。
- 页面只传业务化文案（对象名、动作名），不重复拼接「失败」「请稍后重试」等模板。

## 组件

- `@/components/common/PageHeader`：`{ eyebrow, title, description?, actions?, children? }`——所有页面第一屏都用它。
- `@/components/common/PageBody`：`container max-w-6xl py-10` 的统一页体容器。
- `Card`：1px 边框 + 零阴影；`CardHeader` 底部发丝线；`CardTitle` 自动衬线。
- `Button`：`default` 墨底米字实心；`outline` 发丝线；`ghost` 无底；`link` 带下划线。大写小标用 `<span className="label-mono">` 包一层。
- `Input/Textarea/Select`：直角、白底、聚焦时边框变墨色，不用发光环。
- `.keycap`：键帽（`.keycap` + 内含文字），用于操作说明。

## 图表

recharts 的 `stroke` / `fill` / `tick.fill` 是 **SVG 呈现属性，不解析 `hsl(var(--x))`**（会整条线不显示）。
图表里一律写具体色值：墨 `#17150f`、朱红 `#ce3a2a`、赭石 `#a8823c`、灰字 `#6e6659`、网格 `#e3dccd`、纸 `#f7f4ed`。
其余样式（网格虚线、细轴线、`isAnimationActive={false}`）在 `components/trends/*.tsx` 与 `components/stats/ErrorDistributionChart.tsx` 里有范例。

## 对局画布

`src/game/inkPalette.ts` 是画布唯一取色口（PIXI 需要用数字色值）。中文怪字用衬线，标签用等宽小标，
锁定怪用朱红、进度下划线用赭石；DNA 刻度、粒子、波纹全部只用墨/朱红/赭石三色。

## 已知遗留

- `src/pages/LabPage.tsx` 等 17 处既有 TypeScript 错误（改造前就存在，不在本次范围内）。
- 难度模型与遗传算法均已落地，口径见 [math-model.md](../domain/math-model.md) 与 [genetic-algorithm.md](../domain/genetic-algorithm.md)；前端只负责展示与上报。
