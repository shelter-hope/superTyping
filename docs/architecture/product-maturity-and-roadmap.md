# 产品能力与成熟度评估及演进规划（superTyping）

> 评估对象：`superTyping`（前端 `app-64`，后端 `typingGame`）
> 评估方式：基于仓库代码、配置、文档与目录结构的静态诊断，不修改代码
> 文档状态：现状 + 规划
> 最近更新：2026-12-10，依据 `dc2d5a7` 及此前 15 个提交（详见 §12 变更记录）
> 结论口径：文中「事实」均可通过所列文件/路径复核；「推测」已单独标注，需业务方确认

---

## 0. 结论先行

- **产品形态已经不是单纯的打字游戏**：核心是「自适应打字训练」，外挂了好友 IM、AI 教练、群体智能实验室、文明树、可插拔工作台与管理后台六类能力。核心训练闭环（准备 → 对局 → 结算 → 统计 → 建议）是闭合的，产品完成度高于普通 MVP。
- **主要短板不在「功能有没有」，而在「产品定义、能力边界与运营化」**：
  1. 产品定义未成文：无目标用户画像、成功指标、非目标与版本里程碑；品牌名三套并存（仓库 `superTyping`、README「打字进化游戏」、应用标题「键域」/`keydom`）。
  2. 能力边界混杂：文明树（`civ-svc`）与打字训练无业务关系，却已进入网关与前端应用注册表；实验室（`lab-svc`）是实验工具，与生产主链路未隔离；管理后台是 17 个组件、约 70 个接口的「巨石后台」。
  3. 公共能力重复分散：文件上传有 3 套（头像 / IM 附件 / 词库导入）、通知埋在 `chat-svc`、统计口径分散在 `user-svc` 与 `game-core-svc`、配置分散在系统参数 / 规则 / 模板 / 用户配置 / 怪物配置五类载体。
  4. 工程与运营支撑不均：CI 门禁已建立（`.github/workflows/ci.yml`），已有可选 Prometheus + Grafana + Loki 观测栈（指标、告警、集中日志与总览看板）、备份/容灾/回滚手册，以及镜像构建与发布流水线（`release.yml` → GHCR）；但仍无分布式追踪、计费/客服，部署执行仍为人工；`civ-svc` 已补入 compose 与根 README，但产品定位仍待决策。
- **近期结构治理已见效（事实）**：`libs/remote` / `libs/security` / `libs/testing` 收敛了跨服务客户端、安全链与 ArchUnit 基类；`game-core` 管理端按域拆分、`GameConfigServiceImpl` 拆为 3 个用例服务；`chat-svc` transport/application 分层；工作台目录迁至 `admin-svc`；前端 `social.ts` 拆为 `friends.ts`/`im.ts`，AI 对话收敛到 `features/aichat`，管理端统一 `AdminDataTable`/`useAdminQuery`，并补齐逐局趋势接口。详见 §12。
- **下一步最该做的三件事**：先统一产品定义与命名（止血）；再补新手引导、统计口径与可观测（补短板）；最后把文件/通知/配置平台化，并把文明树、实验室与主线分离（建能力）。

---

## 1. 产品现状摘要

### 1.0 分析范围与前提假设

用户模板中的范围字段未填写，本次按仓库实际内容取值，避免结论悬空：

| 项 | 本次取值 | 来源 / 说明 |
|---|---|---|
| 代码范围 | 仓库全量：`app-64/`、`typingGame/`、`docs/`、根 `README.md`；排除 `.git`、`.idea`、`node_modules`、`target`、`logs` | 目录清单 |
| 技术栈 | 前端 React 18 + TypeScript + Vite + Tailwind + shadcn/ui；后端 Spring Boot 3.3 + JDK 22 + Spring Cloud/Nacos + JPA/Flyway + MySQL + Redis + JWT | `app-64/package.json`、`typingGame/pom.xml`、`README.md` 第 99-132 行 |
| 产品类型 | C 端网页游戏化训练工具，带可插拔工作台（平台化倾向） | `README.md` 第 29-41 行、`workbench/registry.ts` |
| 目标用户 | 希望提升中文打字速度与准确率的人群（未分层） | `app-64/docs/prd.md` 第 9 行 |
| 核心业务场景 | 自适应训练、词库训练、限时冲刺、数据反馈、社交、AI 教练、实验室、文明树、后台管理 | 见 §1.3 |
| 当前版本阶段 | MVP 后期 / 试运行前 | 见 §1.4 依据 |
| 当前主要痛点 | 定位与命名未收敛；公共能力重复；能力边界混杂；运维与工程支撑薄弱 | 见 §0 与 §4 |
| 约束条件 | 用户明确要求「不修改代码，先给分析和方案」；其余（时间、人力、预算、合规）未提供，本文按「不大改架构、最小必要改动」处理 | 用户任务描述；推测项见 §10.2 |
| 分析口径 | 静态代码/配置/文档事实；未启动服务、未做运行时验证；性能与真实数据未测量 | 本次执行方式 |

### 1.1 定位

| 项 | 现状（事实） | 证据 |
|---|---|---|
| 一句话定位 | 「不是刷题库的打字练习：每一局都由你自己的错字，进化出下一局」 | `README.md` 第 5 行 |
| 核心机制 | 遗传出题 + 定向变异 + 难度系数 `Dₜ` 自适应 | `README.md` 第 31、343-345 行；`docs/domain/genetic-algorithm.md`、`docs/domain/math-model.md` |
| 产品形态 | 中文网页游戏化打字训练工具 + 可插拔工作台（应用清单 + iframe 远程应用） | `app-64/src/workbench/registry.ts`、`workbench/RemoteAppHost.tsx`、`docs/frontend/app-integration-guide.md` |
| 应用入口 | 6 个应用：`typing`、`lab`、`civ`、`social`、`ai`、`admin` | `app-64/src/workbench/registry.ts` 第 9-16 行 |
| 品牌命名 | 仓库 `superTyping`；README「打字进化游戏」；应用标题「键域」；品牌资源 `keydom-*` | `README.md`、`app-64/src/workbench/apps/typing.tsx` 第 16 行、`docs/brand/keydom-*.svg` |

**判断**：价值主张清晰且有差异化（错字驱动进化），但**品牌与产品名未收敛**，对外传播与用户认知会持续分裂。

### 1.2 目标用户

| 项 | 现状 | 证据 / 说明 |
|---|---|---|
| 显性用户 | 中文输入法用户中希望提升打字速度与准确率的人群 | `app-64/docs/prd.md` 第 9 行「锻炼玩家打字能力」 |
| 用户画像 | **缺失**：无年龄、职业、水平分层、使用频次、付费意愿等定义 | PRD 全文为功能清单，无人设章节 |
| 角色模型 | 仅 `user` / `admin` 两类；种子账号 `test` / `admin` | `README.md` 第 382-390 行；管理入口 `/admin` |

**判断**：用户是「泛化的一类人」，没有区分「学生 / 办公人群 / 打字教学机构 / 竞技玩家」。这直接导致后续功能取舍缺少依据（例如文明树、实验室究竟服务谁无法回答）。

### 1.3 核心业务场景

```
注册/登录 → 准备（选模式、选字符类型/词库）→ 对局（自适应出题 + 打怪）
        → 结算（得分/准确率/速度/错字）→ 统计与趋势 → 训练建议 / AI 教练
        → 排行 / 好友 / 群聊 / 消息中心
```

| 场景 | 是否闭环 | 证据 |
|---|---|---|
| 自适应训练（`endless`） | 闭环 | `GameMode` 枚举；`game-core-svc/domain/game`；`PreparePage`/`GamePage`/`ResultPage` |
| 词库训练（`dictionary`） | 闭环 | `dict-svc` 系统/自定义词库 + 文件解析；`DictionaryPage` |
| 限时冲刺（`limit`） | 闭环 | README 第 348-353 行；`GameMode` |
| 数据反馈 | 闭环 | `game-core-svc/domain/stats`（字符统计、键位混淆、趋势）；`services/stats.ts` 14 个接口 |
| AI 教练 | 可用但依赖外部 | `ai-svc` + `LlmWorkflowClient`（Coze workflow）；未配置 `AI_LLM_API_KEY` 时只返回提示 |
| 社交 | 闭环（IM 能力偏重） | `chat-svc`：消息、群聊、贴纸、附件、撤回、转发、搜索、通知；`user-svc` 好友关系 |
| 群体智能实验室 | 独立可用 | `lab-svc`：`boids` / `pso` / `ant-colony` / `genetic`；`LabPage` |
| 文明树 | 独立可用，但与主线无关 | `civ-svc`（8089）公开只读 `GET /api/v1/civ/tree`；`CivPage` + `pixi.js` |
| 管理与运营 | 有，但堆在一个后台 | `admin-svc` 代理 + `AdminPage` 与 17 个 `components/admin/*` |

### 1.4 当前版本阶段

**判断：MVP 后期 / 试运行前（Feature-complete MVP，Productization 不足）。**

依据（事实）：

- 核心闭环、社交、AI、实验室、后台均已实现，且有 60 个后端测试类（含每服务 `ArchitectureTest`）与 25 个前端测试文件；逐局趋势接口与页面已补齐。
- 上线设施部分补齐：已有 CI 门禁（`.github/workflows/ci.yml`，push/PR 执行 `mvn -B test` 与 `pnpm test`/`pnpm run build`），可选 `observability` profile 提供 Prometheus 指标/告警、Loki+Promtail 集中日志与 Grafana 总览看板；已有镜像构建与发布流水线（`release.yml` → GHCR）与 staging/prod 环境模板，但部署执行仍人工、无分布式追踪；无计费、多租户、OAuth/邮件/短信能力（`typingGame/**/*.java` 检索无相关实现）；AI 已补按自然日的对话次数/字符配额（Redis 计数）。
- 文档一致性本轮已改善：`civ-svc` 已补入根 README 服务表与 compose，`app-64/docs/API.md` 已移除对废弃 `src/db/api.ts` 的统一出口描述；用户手册、运营手册与验收用例集已补齐（`docs/guides/`）。

---

## 2. 产品能力地图

### 2.1 能力分层

| 层 | 能力 | 现状 | 证据 |
|---|---|---|---|
| L0 基础设施 | 网关、注册发现、鉴权库、共享内核 | 有，较规范 | `api-gateway`、`libs/kernel`、`libs/security`、每服务 `ArchitectureTest` |
| L1 平台能力 | 账号认证、工作台应用注册（已迁至 `admin-svc`）、远程应用宿主、后台代理、操作日志 | 部分平台化 | `auth-svc`（JWT/票据）、`admin-svc` `RemoteAppCatalogService`/`WorkbenchAppsController`、`workbench/*` |
| L2 公共业务能力 | 文件、通知、统计、配置、词库、搜索 | 分散/重复 | 见 §2.3 |
| L3 核心业务能力 | 对局引擎、自适应、结算、排行、训练建议 | 完整 | `game-core-svc/domain/{game,record,stats,leaderboard,model}` |
| L4 增值业务能力 | AI 教练、社交 IM、实验室、文明树 | 有，边界待收敛 | `ai-svc`、`chat-svc`、`lab-svc`、`civ-svc` |
| L5 运营能力 | 后台管理、内容运营、数据分析、计费/客服 | 仅后台 CRUD | `admin-svc` + `AdminPage` |

### 2.2 已有 / 缺失能力

| 能力域 | 已有 | 缺失或薄弱（事实/推测） |
|---|---|---|
| 训练核心 | 三种模式、遗传出题、定向变异、难度模型、怪物类型、结算 | 专项训练包已补（设置页按最近 20 局与易错字符生成 3 节计划，可一键应用推荐配置）；新手引导、训练目标、结算页复盘对比已补最小闭环 |
| 内容 | 系统词库、自定义词库、txt/doc/docx 解析、公开可见性 | 词库质量分级、审核流程、版权/来源标注（推测） |
| 数据反馈 | 字符统计、键位混淆、趋势、训练建议、排行榜（总/周/月） | 个人数据导出、跨周期对比报告、可分享成就（事实：`services/` 无导出/分享接口） |
| 社交 | 好友申请/拉黑、私聊、群聊、贴纸、附件、撤回、转发、消息搜索 | 关系链推荐、群管理进阶、消息端到端安全（推测） |
| AI | 多会话、历史分页、训练摘要、读取真实对局、内容安全兜底（输入违禁词/超长拒绝、输出脱敏）、外部审核适配（HTTP 可配置，默认关闭、失败默认拒绝） | 费用核算、审核服务真实账号联调（事实：多供应商适配、每日配额、本地关键词兜底与外部审核适配已补；仍无按供应商计价与生产审核服务凭据） |
| 平台 | 应用清单、远程 iframe 应用、票据代换、开放读 API 与 API Key（scope 授权、哈希存储、实时吊销、按密钥固定窗口限流与每日配额、今日/近 7 天调用量与按日明细） | 应用商店/上架审核、对外文档站点、应用与 API 计费（推测） |
| 运营 | 用户/记录/词库/排行/统计/规则/怪物/通知/日志 | 活动/任务/成长体系、客服工单、A/B 实验、内容审核台 |
| 支撑 | JWT、角色、网关限流、内部接口隔离、Prometheus 告警/Loki 日志/Grafana 看板 | 细粒度 RBAC、MFA、密钥管理、隐私合规流程、分布式追踪 |

### 2.3 重复 / 分散能力

| 能力 | 重复/分散表现 | 最近变化（截至 `dc2d5a7`） | 证据 |
|---|---|---|---|
| 文件上传与存储 | 三套实现：头像 `/uploads/**`（`user-svc`）、IM 附件（`chat-svc` `ChatAttachmentService`）、词库文件（`dict-svc` `DictionaryFileStore`/`DictionaryTextParser`） | 契约已整合：三处共用 `libs/kernel` `FilePolicy`（文件名清洗、扩展名/MIME 白名单、大小上限、路径越界防护）；存储目录与下载鉴权仍按服务保留（头像/词库公开读、IM 走会话 ACL），对象存储适配未做 | 各服务 `support` 只保留业务元数据与存储实现 |
| 通知 | 系统通知实体在 `chat-svc`（`SystemNotification`、`NotificationQueryService`），好友事件由 `user-svc` 的 `FriendEventPublisher` 推动，后台发布走 `admin-svc` 代理 | 部分整合：列表/已读/去重已统一入口，独立通知平台未做 | 仍与 IM 同服务，生产端事件未抽象 |
| 统计口径 | `user-svc` 有 `UserDailyStats`、`UserInfoSnapshot`；`game-core-svc` 有 `CharacterStats`、`KeyConfusion`、`StatsService`；后台同时读取两边 | 新增逐局趋势接口，但双源未合并 | `RoundTrendPointDTO`、`StatsServiceImpl`、`UserDailyStats` |
| 配置 | 系统参数、配置模板、游戏规则（草稿/发布/版本/模拟）、用户应用配置、模式配置、怪物配置并行 | `GameConfigServiceImpl` 已拆为 `CharacterConfigService`/`RecommendationService`/`GameSessionService`，载体仍多 | `admin.ts` 中 6 组配置接口；`game-core` `GameRuleAdminController` |
| 前端应用壳 | 各应用导航、加载、空态、错误提示自建；仅 `appNav`/`immersive` 做路由级抽象 | 管理端统一 `AdminDataTable`/`useAdminQuery`，AI 收敛到 `features/aichat`，应用级壳仍未统一 | `components/admin/AdminDataTable.tsx`、`features/admin/useAdminQuery.ts`、`workbench/types.ts` |
| 品牌命名 | 三套名称并存 | 未变 | 见 §1.1 |

### 2.4 巨石 / 混杂能力

| 对象 | 规模/表现 | 风险 | 最近变化 |
|---|---|---|---|
| `game-core-svc` | 单服务承载 `game`、`record`、`stats`、`leaderboard`、`model` 五域，控制器 15 个 | 进程级耦合仍在；容量无法按域独立伸缩 | 管理端已按域拆分；T18 已清空跨域 repository 白名单，五域读写统一经领域 service 门面（`GameRecordQueryService`/`UserModelService`/`MonsterDataService`/`LeaderboardService#syncBestEntry` 等） |
| `admin-svc` + 后台前端 | 17 个管理组件、约 70 个前端管理接口；后端是通用 `/**` 代理 + 工作台目录 | 运营流程仍堆在一个入口，但权限已按三分域隔离 | 导航按平台/内容/数据分组；`AdminDomainPolicy` 服务端分区拦截；新增 `AdminDomainPolicyTest` |
| `chat-svc` | IM + 群聊 + 贴纸 + 附件 + 搜索 + 通知 | 通知仍被 IM 绑定 | transport/application 已分层（`support/im` 与 `service/application`） |
| `civ-svc` | 独立产品形态（3D 文明时间轴、学习资料），与打字训练无数据/流程交集 | 稀释产品定位，占用网关、前端应用位与维护成本 | 种子版本化 + 只读缓存；已补入 compose/根 README，产品定位待决策 |
| `lab-svc` | 实验算法与预设，属于运营/研究工具 | 与生产主链路未隔离，误用时影响面不可控 | 已隔离：默认不启动、前端默认不注册路由（T22） |

### 2.5 核心能力模块诊断

| 模块 | 现状能力（事实） | 主要问题 | 边界建议 |
|---|---|---|---|
| 对局核心 | `app-64/src/game/` 引擎 + `pages/{Prepare,Game,Result}Page` + `game-core-svc/domain/game`；三模式与怪物类型；`PreparePage`/`HomePage` 逻辑已下沉 `features` 并补单测 | 与 `record`/`stats` 同服务；结算后的复盘与目标能力缺失 | 保持核心稳定；先模块化再考虑拆服务（S3） |
| 词库 | `dict-svc` 系统/自定义词库、txt/doc/docx 解析、`DictionaryPage`；网关保留 `/dictionary` 兼容别名 | 文件解析与存储自建一套；词库质量与来源治理缺失（推测） | 文件能力并入统一文件域（I1）；词库治理后置 |
| 数据反馈 | `game-core-svc/domain/stats`（字符统计、键位混淆、趋势）+ `services/stats.ts` + `TrendsPage`/`ProfilePage`；新增 `GET /api/v1/stats/round-trend`，趋势页可切换逐局/聚合；新增 `GET /api/v1/export/my-data`（JSON/CSV） | 与 `user-svc` 日统计双源；同水平对比、个人导出、跨周期对比已补 | 统一指标字典（I3）；导出已补（T20）；跨周期对比已补（`/stats/period-comparison` + 趋势页）；成就卡为前端 Canvas 生成，无新增接口 |
| 社交 IM | `user-svc` 好友关系/拉黑 + `chat-svc` 私聊、群聊、贴纸、附件、撤回、转发、搜索、通知；前端 `friends.ts`/`im.ts` 分域，`ChatPage` 逻辑下沉 `features/im` | 通知寄生 IM；聊天能力明显超出训练社交所需 | 通知独立（I2/S5）；IM 控制边界不扩音视频 |
| AI 教练 | `ai-svc` 会话/历史/训练摘要 + `AiCompletionGateway`（Coze / OpenAI 兼容双适配）+ `AiQuotaGuard`（按自然日次数/字符配额）+ `AiContentSafetyGuard`（违禁词输入拒绝/输出脱敏）+ `HttpContentModerationService`（外部审核 HTTP 适配，默认关闭、失败默认拒绝） | 已可配置切换与失败降级，限制单用户每日用量，具备关键词兜底与可插拔外部审核；仍无费用核算、生产审核凭据与本地小模型兜底 | 后续补审核服务真实联调与成本核算（S7 后续） |
| 实验室 | `lab-svc` 算法目录/预设/运行快照 + `LabPage` | 已标记实验域；默认不启动、前端默认不注册路由（T22） | 保持隔离，后续转正需补权限与容量评估（S2） |
| 文明树 | `civ-svc` 时代/领域/技术节点只读 + `CivPage`（`pixi.js`） | 已按「外置为独立子产品」执行：启动台隐藏、直链保留、compose `civ` profile、根 README 单列 | 后续独立发布与入口（S1 已决策） |
| 工作台平台 | `workbench/registry.ts`、`RemoteAppHost`、`remoteBridge`；应用目录已迁出 `auth-svc`，归 `admin-svc` `RemoteAppCatalogService`/`WorkbenchAppsController` | 平台壳与业务应用仍有耦合；`admin-svc` 同时承担 BFF 与平台目录，边界需固化；应用上架/配额缺失 | 固化平台边界（S8）；上架流程后置 |
| 后台 | `admin-svc` 通用代理 + `AdminPage` + 17 个 `components/admin/*`；导航按三分域分组，`AdminDomainPolicy` 按角色与路径拦截 | 更细的审核/客服工作台与自定义权限未做；后端仍是通用代理 | 三分域已落地（I4/S4 最小闭环） |
| 账号与安全 | `auth-svc` 凭证/JWT/刷新/吊销/票据 + `libs/security` + 网关限流（内存/Redis 双后端） | 角色粒度粗、审计覆盖窄 | 权限与审计补齐（T9） |

---

## 3. 成熟度评估

### 3.1 评分模型

采用 L1–L5：

| 等级 | 定义 |
|---|---|
| L1 初始 | 能力存在但临时、依赖人工、无标准 |
| L2 可重复 | 有实现但分散，靠约定维持，缺统一治理 |
| L3 标准化 | 有统一规范/入口/流程，可稳定交付 |
| L4 可度量 | 有指标、监控、门禁，可量化改进 |
| L5 持续优化 | 平台化、自动化、可自我演进 |

目标等级按「MVP 后期 → 试运行」阶段设定，不一律追求 L5。

### 3.2 评估表

| # | 维度 | 当前 | 目标 | 评分依据（证据） | 关键差距 | 提升动作 | 优先级 | 工作量 |
|---|---|---|---|---|---|---|---|---|
| 1 | 产品定义 | L2 | L3 | 有清晰一句话价值主张（`README.md` L5）与 PRD 功能清单（`app-64/docs/prd.md`）；但无用户画像、成功指标、非目标；品牌三套名 | 定位未成文、取舍无依据 | 输出一页产品定义（用户/场景/指标/非目标/命名），全仓统一 | P0 | S |
| 2 | 功能完备度 | L3 | L4 | 核心链路闭环（准备→对局→结算→统计→建议）；三模式、排行、AI、IM、逐局趋势、历史/同水平对比、个人数据导出、跨周期对比、成就分享、专项训练包、AI 每日配额、AI 内容安全兜底、外部审核适配、开放读 API 与 API Key 均已实现 | 生产审核服务凭据与 AI 成本核算未做 | 接入审核服务真实联调与按供应商计价（可在阶段 D 后按需） | P2 | M |
| 3 | 能力结构 | L2 | L3 | 代码级重复已由 `libs/remote`/`libs/security`/`libs/testing` 收敛，前端社交拆分、AI 单内核、管理端表格统一；但文件/通知/统计/配置四类产品级公共能力仍分散（§2.3），`civ` 与主线混杂 | 产品级公共能力未平台化、边界未固化 | 按 §5/§6 清单继续整合与分离（代码结构部分已完成） | P0 | L |
| 4 | 用户体验与一致性 | L2 | L3 | 有统一工作台 Manifest 与 UI 文档；管理端已统一 `AdminDataTable`/`useAdminQuery`，AI 对话单内核，页面逻辑下沉；但应用级导航/三态未统一，无 i18n | 加载/空/错态仍不统一；文案风格不一；仅中文 | 抽出统一 App Shell 与应用状态组件；建立文案规范 | P0 | M |
| 5 | 架构与可扩展性 | L3 | L4 | `libs/kernel` + `libs/security` + `libs/remote` + `libs/testing`；7 包模板、共享 ArchUnit 基类、网关单份路由、远程应用桥；`game-core` 五域逻辑模块化完成（跨域 repository 白名单已清空） | `civ-svc` 未进 compose；`game-core` 五域仍同进程；无事件总线 | 先修交付一致性；再做物理拆分与异步事件 | P1 | L |
| 6 | 数据与集成 | L2 | L3 | 内部接口 `/api/v1/internal/**` + 网关 404 隔离；新增逐局趋势 API；前端类型按域拆分，OpenAPI 生成完成评估；AI 已加供应商适配层与每日配额；个人数据导出已上线（JSON/CSV）；开放读 API 与 API Key 已上线（`/api/v1/open/**`，哈希存储+scope+实时吊销） | 数据资产平台化刚起步（仅两个只读端点、无用量统计/计费） | 统一指标口径；按需扩展开放端点与调用量统计 | P1 | M |
| 7 | 安全与合规 | L2 | L3 | JWT + 三角色体系（超级管理员/平台/内容/数据）、后台三分域拦截、网关限流（内存/Redis 双后端）、内部路径 404、后台写操作审计、账号注销与数据保留期自动清理 | 无审核/客服等更细角色、MFA、对外隐私政策/用户协议、密钥管理；local 配置含默认口令 | 权限模型分级；敏感操作全审计；密钥外置；补隐私政策 | P0 | M |
| 8 | 运维与可观测 | L2 | L3 | 有 Actuator 健康/指标/日志调级端点；网关生成并透传 `X-Trace-Id`，各服务写入 MDC、日志带 trace；`observability` profile 含 Prometheus 抓取与 5 条告警、Loki+Promtail 集中日志（7 天保留）、Grafana 自动装配总览看板（存活/5xx/P95/堆/限流/错误日志）；已补备份/容灾/回滚手册 | 无分布式追踪与容量基线；本地临时实例已完成数据层+服务层恢复演练，staging 目标环境待复演 | 补容量压测与基线；staging 复演并归档演练记录；按需接追踪 | P0 | M |
| 9 | 交付与文档 | L3 | L4 | 根 README、`docs/README.md` 索引、PRD、API、架构、部署与冒烟脚本齐全；`civ` 交付已对齐、`API.md` 已修正；已补用户手册、运营手册、验收用例集与备份/容灾手册 | 发布版本号与节奏仍未制度化 | 建立版本节奏与发布清单；定期回归验收用例 | P1 | S |
| 10 | 工程效能与团队协作 | L3 | L4 | 已有 CI 门禁（`.github/workflows/ci.yml`：后端 `mvn -B test`、前端 `pnpm test`/`build`）与镜像发布流水线（`.github/workflows/release.yml` → GHCR）；60 个后端测试类、25 个前端测试文件、共享 ArchUnit 基类、管理路由一致性测试 | 无覆盖率门禁、部署执行仍人工、无发布版本规范 | 补覆盖率门禁、部署自动化、版本号/变更日志 | P0 | M |
| 11 | 商业化/运营支撑 | L1 | L2 | 无计费/套餐/客服；仅有管理后台 CRUD、通知发布与 AI 每日用量配额 | 无法承载增长与运营 | 先做运营配置与活动位；计费按验证结果再定 | P2 | M |
| 12 | 版本规划 | L2 | L3 | 已有本路线图、`code-structure-integration-plan.md` 与产品验收用例集（`docs/guides/acceptance-cases.md`）；但仍无版本号与固定发布节奏 | 规划与验收有文档、发布未版本化 | 建立版本节奏、里程碑与发布清单 | P0 | S |

### 3.3 成熟度总评

- 当前综合约 **L2**（可重复但未标准化），但**工程效能已由 L2 升至 L3**：核心玩法、架构与工程质量优于同阶段项目，产品治理与运营支撑仍落后。
- 最成熟的维度：功能完备度（L3）、架构与可扩展性（L3）、交付与文档（L3）、工程效能与团队协作（L3）。
- 最薄弱的维度：运维与可观测（L1）、商业化/运营支撑（L1）、能力结构（L2）、用户体验与一致性（L2）、数据与集成（L2）、版本规划（L2）。

---

## 4. 当前「不够」的具体表现

### 4.1 功能

1. **新手路径已补最小闭环**：首页对 0 局账号展示 3 步引导（`FirstRunGuide`），可跳过并本地记忆；教程内容仍缺；专项训练包已补（设置页 3 节计划与一键应用）。
2. **训练目标体系已补最小闭环**：支持自然周 / 自然月目标（对局数 + 可选准确率），进度按 `user_daily_stats` 实时聚合；专项训练包已补；打卡、阶段达成仍缺。
3. **复盘对比已补最小闭环**：趋势页支持逐局/聚合切换（`GET /api/v1/stats/round-trend`），结算页新增 `GET /api/v1/stats/round-comparison`，展示本局 vs 本人同模式历史均值/最佳 vs 同水平（准确率 ±5、近 30 天）玩家均值；分组报告仍缺（个人导出已补，见第 4 条）。
4. **个人数据已可携带**：新增 `GET /api/v1/export/my-data?format=json|csv`，以登录态确定导出主体；JSON `schemaVersion=1` 含档案、对局与字符统计，CSV 带 UTF-8 BOM 与固定表头；跨周期对比报告与成就分享已补（成就卡在前端用 Canvas 生成 PNG，并支持复制文字版，无新增后端接口）。
5. **AI 可用性依赖外部配置**：未配置 `AI_LLM_API_KEY` 时只提示未配置，无本地规则型兜底回答（README 第 377 行）。

### 4.2 能力结构

1. **文件能力已统一上传契约**：头像、IM 附件、词库导入共用 `FilePolicy` 的清洗、扩展名/MIME、大小与路径安全规则；存储目录、业务元数据与下载鉴权仍按服务边界保留（I1 部分完成，对象存储适配未做）。
2. **通知已补统一入口，但仍寄生在 IM**：通知中心已统一系统通知/系统私信/自助表情的列表、已读与去重（`GET /messages/system`、`POST /messages/system/read-all`），但 `SystemNotification` 仍与消息同服务，生产端事件与独立服务化未做。
3. **统计口径多源**：`user-svc` 的日统计与快照、`game-core` 的字符统计并存，后台跨服务拼装，口径漂移风险高。
4. **配置载体过多**：系统参数、配置模板、规则草稿/版本、用户配置、模式配置、怪物配置六套入口。
5. **后台已按三分域分层**：17 个管理组件仍共用一套壳，但导航按「平台管理 / 内容运营 / 数据分析」分组，角色可见范围由前端过滤 + admin-svc `AdminDomainPolicy` 服务端拦截双重保证；三域管理员无法跨区操作，数据域默认只读，角色分配仅超级管理员。
6. **代码级重复已收敛**：4 份 `UserProfileClient`、9 份 `SecurityConfig`、10 份 `ArchitectureTest` 已分别收敛到 `libs/remote`、`libs/security`、`libs/testing`（见 §12）。

### 4.3 体验一致性

1. 各应用仍自建导航与页脚，仅靠 `appNav`/`immersive` 开关控制（`workbench/types.ts`）；管理端表格与 AI 对话已统一，应用级壳未统一。
2. 加载/空/错误三态无统一组件约束，PRD 与规则要求三态但代码层无强制。
3. 全部中文硬编码，无 i18n 基础，后续扩展英文打字或多语言成本高（事实：无 i18n 依赖/调用）。
4. 品牌名与页面标题不统一，影响信任感。

### 4.4 数据与集成

1. 开放读 API 与 API Key 已落地：`/api/v1/open/leaderboard`、`/api/v1/open/dictionaries` 由网关统一校验 `X-API-Key` 与 scope，密钥以 SHA-256 哈希存储、创建时明文仅返回一次、吊销实时生效；管理入口在后台「开放 API Key」页签（写操作仅超级管理员）。调用量统计已补：列表返回今日/近 7 天次数，`GET /admin/api-keys/{id}/usage` 提供按日明细，计数在 auth-svc 校验通过后写 Redis 并按自然日保留 8 天，Redis 故障降级为 0 不影响鉴权。仍缺按密钥的配额/限流与对外文档站点。
2. 内部服务调用已由 `libs/remote` 统一客户端与 `failOpen/failClosed` 策略，但仍有 5 组 `InternalAdmin` 查询契约分散在各服务。
3. AI 已加供应商适配层（`AiCompletionProvider` + `AiCompletionGateway`，支持 Coze / OpenAI 兼容协议与失败降级），并补每日对话次数/字符配额（`AiQuotaGuard`，Redis 计数、429 拦截、故障放行）与关键词级内容安全兜底（`AiContentSafetyGuard`：输入违禁词/超长拒绝且不扣配额，输出命中词替换为掩码，日志不落原文）；外部审核已提供可配置 HTTP 适配（`ai.moderation.*`，默认关闭、失败默认拒绝），仍无按供应商的费用核算与生产审核服务凭据（事实：`ai.llm.provider`、`ai.llm.fallback-providers`、`ai.quota.*`、`ai.safety.*`、`ai.moderation.*`）。
4. 逐局趋势已补，但报表仍集中在后台概览，缺少面向用户/运营的导出与同水平对比。

### 4.5 安全与合规

1. 角色已从 `user`/`admin` 扩展为 `user` + 超级管理员 + 三域管理员（`platform_admin`/`content_admin`/`data_admin`）；审核、客服等更细角色与 MFA 仍未做（事实：admin-svc 按分区拦截，前端 `isAdminRole` 判定入口）。
2. 审计只覆盖后台写操作（`AdminProxyController` 第 63-66 行），用户侧敏感操作（改密、注销、导出）未统一审计。
3. 本地默认口令与开发 JWT 密钥写入配置（README 第 270-273、382-390 行），部署需强约束。
4. 无对外隐私政策与用户协议；账号注销、数据导出与保留期自动清理已实现（清理任务默认关闭，需 staging dry-run 验证后开启）。
5. 网关限流已支持 Redis 分布式后端：默认内存固定窗口（桶数量上限、旧窗口自动淘汰），设置 `typing.gateway.rate-limit.backend=redis` 后按 Lua `INCR+PEXPIRE` 原子计数、多实例共享限额，Redis 故障或超时自动放行；compose 与 staging/prod 模板默认 Redis（事实）。

### 4.6 运维与可观测

1. 指标、告警、集中日志与看板已接入：`observability` profile 提供 Prometheus（5 条告警）、Loki+Promtail（容器日志自动发现、7 天保留）、Grafana（数据源与总览看板自动装配）；仍未做分布式追踪与容量基线。
2. 备份/恢复、容灾与回滚手册已补（`docs/guides/backup-and-recovery.md`，含恢复步骤与季度演练清单）；容量评估仍待做，生产架构描述见 `docs/architecture/production-architecture.md`。
3. 业务规则已具备版本/灰度/回滚，但服务发布仍是全量重启，部署层无灰度与自动回滚。
4. `civ-svc` 已进入 compose，`deploy/smoke.ps1` 已覆盖；默认起栈不含观测组件，需 `--profile observability` 显式开启 Prometheus/Loki/Promtail/Grafana。

### 4.7 文档与交付

1. `civ-svc` 已在根 README 服务表、`docker-compose.yml` 与冒烟脚本中对齐（本轮已修）。
2. `app-64/docs/API.md` 第 53 行仍称 `src/db/api.ts` 为统一出口，与「`@/db/api` 已废弃」规则冲突。
3. 用户使用手册、运营操作手册与验收用例集已补齐（`docs/guides/user-manual.md`、`operations-manual.md`、`acceptance-cases.md`）。
4. `docs/README.md` 索引较完整；已补产品规划（本文）、代码结构整合计划与 C9 手册/验收分区。

### 4.8 工程效能

1. 已有 CI 门禁（`.github/workflows/ci.yml`，push/PR 触发后端测试与前端测试/构建）与镜像发布流水线（`.github/workflows/release.yml`，构建 10 个镜像推送 GHCR 并归档前端 dist）；部署与回滚仍按 [部署手册](../guides/deploy-and-release.md) 人工执行（事实）。
2. 无覆盖率门禁；本地仍以 `mvn -o test` / `pnpm test` 为准（`AGENTS.md` Gates），CI 首次运行需联网解析依赖。依赖漏洞由 `security.yml`（Trivy）报告，当前不阻断合并；Dependabot 每周提 PR。
3. 前端依赖存在疑似未使用项：`video-react`、`qrcode`、`input-otp`、`embla-carousel-react`、`eventsource-parser`、`streamdown`、`react-day-picker`、`vaul` 在 `app-64/src` 检索为 0 引用（事实，检索口径为 `src/**/*.ts,tsx`）。
4. 无发布版本号/变更日志规范（`package.json` 固定 `0.0.1`）。

### 4.9 商业化/运营

1. 无套餐、支付、发票、客服工单（事实：后端检索无 `billing/subscription`；AI 已有每日用量配额，但不属于商业套餐）。
2. 无活动、任务、成长体系、邀请裂变。
3. 无内容审核台与举报处理流程（IM 有拉黑，但无举报）。

### 4.10 版本规划

1. 已有路线图与执行计划（本文 + `code-structure-integration-plan.md`），并补齐产品验收用例集；但仍无版本号、固定发布节奏与发布清单。
2. 历史计划文档在 `docs/archive/*`，与当前状态仍未建立追溯关系。
3. 范围蔓延风险仍在：文明树这类与主线无关的能力已进入产品并占用应用入口。

---

## 5. 需要整合的清单

| # | 对象 | 问题 | 整合方式 | 服务的产品目标 | 收益 | 风险 | 优先级 |
|---|---|---|---|---|---|---|---|
| I1 | 文件上传/存储（头像、IM 附件、词库导入） | 三套实现，校验/存储/鉴权标准不一 | 抽 `file` 公共能力：统一上传接口契约、类型/大小白名单、存储适配（本地/对象存储）、下载鉴权；各服务只保留业务元数据 | 体验一致 + 降低重复开发 | 一套安全基线；后续接 CDN/OSS 只改一处 | 迁移期需兼容旧 URL；需处理存量文件 | P1 |
| I2 | 通知（系统公告、好友事件、游戏事件） | 通知埋在 `chat-svc`，来源分散 | 建通知中心：统一通知模型（类型/渠道/已读/去重）、生产端事件、消费端列表；先做模块，稳定后独立服务 | 统一触达 + 运营可配置 | 公告/活动/好友/系统消息一致体验；后台一次发布全端可达 | 与 IM 消息语义混淆；需定义「消息 vs 通知」边界 | P1 |
| I3 | 统计指标（用户日统计 vs 字符统计） | 两服务各存一份聚合，口径可能漂移 | 定义指标字典与唯一事实源：原始事件归 `game-core`，`user-svc` 只读或改为查询；统一日/周/月口径 | 数据可信 + 报表一致 | 后台、个人页、AI 教练使用同一口径 | 需数据回填与对账 | P0 |
| I4 | 管理后台（17 组件 / 70 接口） | 巨石后台，权限与场景未分层 | 按「平台管理 / 内容运营 / 数据分析」三域重组导航与接口分组；引入运营角色 | 运营可分工 + 降低误操作 | 审核、客服、运营各自可用；审计更清晰 | 改动面大，需分步迁移路由 | P1 |
| I5 | 前端应用壳（导航/状态/权限） | 各应用自建，体验不一致 | 抽出统一 App Shell：导航、面包屑、加载/空/错误态、权限守卫、错误边界 | 体验一致 + 接入成本下降 | 新应用接入只写业务页 | 需兼容现有 `appNav`/`immersive` | P0 |
| I6 | API 契约（响应体/分页/错误码） | `ResultMessage` 已统一，但分页字段与错误码各服务自定 | 在 `libs/kernel` 固化分页 DTO、错误码枚举、时间格式；前端统一解析 | 契约稳定 + 联调效率 | 减少前端特殊判断；文档可自动生成 | 存量接口需兼容期 | P1 |
| I7 | 配置（系统参数/规则/模板/用户配置/怪物配置） | 多套载体，缺少统一读取；游戏规则已版本化并支持灰度 | 建配置域：分层（平台默认 → 模式 → 用户）、统一读取接口、规则版本与灰度发布 | 运营可调 + 风险可控 | 规则变更可回滚、可模拟、可审计 | 配置优先级与缓存一致性 | P1 |
| I8 | AI 供应商 | ~~仅 Coze workflow~~ 已完成适配层（Coze / OpenAI 兼容 + 降级） | 补成本/配额与本地兜底 | 降低供应商锁定 | 可切换与降本；可做本地兜底 | 成本统计需额外埋点 | P2（适配层已完成） |
| I9 | 品牌与命名 | 三套名称 | 统一对外名与代码内标识：确定产品名、应用名、域名/包名映射 | 定位清晰 | 传播一致、降低认知成本 | 改名涉及文档与资源，需一次到位 | P0 |
| I10 | 搜索能力 | 仅 IM 消息搜索 | 暂不建统一搜索平台；先把 `MessageSearchService` 抽为可复用接口，其他域需要时再扩展 | 避免过度设计 | 保留扩展点，不提前建设 | 过早平台化会拖慢主线 | P2 |

**进展（截至 `dc2d5a7` + 2026-12-10 执行）**：I4 部分完成（`AdminDataTable`/`useAdminQuery` 统一，三分域未做）；I5 部分完成（管理端表格、AI 单内核、`ChatPage`/`PreparePage`/`HomePage` 逻辑下沉，应用级壳未统一）；I6 部分完成（前端类型按域拆分、OpenAPI 生成已完成评估，分页/错误码未统一）；I7 部分完成（游戏规则已具备草稿/发布/版本/按版本模拟/比例+白名单灰度/显式回滚，多实例缓存失效已通过 Redis Pub/Sub 广播在提交后失效；游戏运行态配置已统一读取——平台→模式→用户分层解析、来源标注与只读接口，难度投影同步走同一门面；系统参数、配置模板、用户侧配置载体仍分散，统一读取未全覆盖）；I1 部分完成（`libs/kernel` `FilePolicy` 统一三处上传契约，对象存储与下载入口统一未做）；I2/I3/I8/I9/I10 相关能力见 §7 与 §9 进展。

---

## 6. 需要分离的清单

| # | 对象 | 问题 | 分离方式 | 目标能力边界 | 服务的产品目标 | 风险 | 优先级 |
|---|---|---|---|---|---|---|---|
| S1 | 文明树 `civ-svc` / `CivPage` | 与打字训练无业务交集，已进入网关与应用注册表 | 已决策并执行：外置为独立子产品（启动台隐藏、直链保留、compose `civ` profile、独立数据库 `typing_game_civ`） | 核心产品只保留「训练 + 反馈 + 社交 + AI」 | 聚焦定位，减少维护面 | 独立发布流程待补 | P1（已完成） |
| S2 | 实验室 `lab-svc` | 研究/实验工具与生产主链路未隔离 | 标记为「实验室」独立应用，数据与生产隔离；生产默认不引用 | 实验域只服务算法验证与内容生产 | 降低生产风险 | 实验结论到生产的通道需另行设计 | P1 |
| S3 | `game-core-svc` 五领域 | 对局、记录、统计、排行、模型同进程 | 逻辑模块化已完成（包边界 + 跨域 service 接口 + ArchUnit 白名单清空），后续按容量与团队决定是否物理拆分 | `game`（引擎）/`record`（事实）/`stats`（派生）/`leaderboard`（读模型）/`model`（参数） | 可独立演进与扩容 | 过早拆服务会增加运维成本；先模块后服务 | P1（逻辑模块化已完成） |
| S4 | 管理后台 | 平台管理、内容运营、数据分析混在一起 | 按角色拆导航与接口分组；数据导出/审核独立工作台 | 平台运维 / 内容运营 / 数据分析三条线 | 运营可分工、权限最小化 | 需要角色模型先到位 | P2 |
| S5 | `chat-svc` 的通知 | IM 与通知耦合 | 通知先做模块（独立表 + 独立 API），稳定后迁出 | IM 只负责会话消息；通知负责系统/业务触达 | 非聊天场景不再依赖 IM | 与 I2 联动，避免重复建设 | P2 |
| S6 | 稳定核心规则 vs 运营实验配置 | 规则、怪物、参数可被后台直接改 | 核心规则代码化 + 版本化；运营参数走配置域与灰度；实验能力隔离 | 核心稳定、运营灵活 | 降低误配置导致的全局故障 | 需要规则版本与回滚机制 | P1 |
| S7 | AI 外部依赖 | ~~`ai-svc` 直接依赖 Coze~~ 已通过适配层隔离，失败降级为统一文案 | 保持 AI 为可替换增强能力 | 主流程不被外部供应商中断 | 本地小模型兜底待评估 | P2（已完成） |
| S8 | 前端工作台平台 vs 业务应用 | 平台壳与业务应用仍有耦合 | 明确 `workbench` 只做注册/路由/生命周期/远程宿主；业务全部在 `pages`+`features` | 平台与应用解耦 | 新应用接入标准化 | 需清理平台层业务引用 | P1 |
| S9 | 好友关系 vs 会话 | 关系在 `user-svc`，会话在 `chat-svc`，守卫跨服务 | 保持现状但固化契约：关系写归 `user-svc`，会话写归 `chat-svc`，只读通过内部接口 | 关系域 / 通信域清晰 | 避免双写与循环依赖 | 现有 `CanMessageGuard` 需保持单向 | P2 |
| S10 | 非核心能力（文明树、实验室、重型 UI 依赖） | 占用主线资源 | 按阶段延后或外置；清理未使用依赖 | 主线只留验证过的能力 | 提升交付速度 | 需产品负责人拍板取舍 | P2 |

**进展（截至 `dc2d5a7` + 2026-12-10 执行）**：S3 部分完成（`game-core` internal admin 按域拆分、配置服务拆分；物理拆分未做）；S4 部分完成（管理端表格壳统一，三分域未做）；S5 部分完成（`chat-svc` transport/application 分层，通知仍未迁出）；S8 部分完成（工作台目录已迁至 `admin-svc`，平台壳与业务应用仍未完全解耦）；S1 产品决策未做（compose/README 交付已补齐）；S2/S6/S7/S9/S10 未开始（S6 的配置服务拆分已落地，规则版本/灰度未做）。

---

## 7. 产品规划建议

### 7.1 MVP 应补什么（当前版本收口）

目标：让「新用户第一次来能练起来、练完看得懂、数据不打架、上线可运维」。

| 事项 | 说明 | 验收标准 |
|---|---|---|
| 产品定义一页纸 | 用户、场景、价值、指标、非目标、命名 | 全仓命名统一；README/应用标题/文档一致 |
| 首次使用引导 | 3 步内完成第一次对局（选模式→试打→看结果） | 新账号从登录到完成首局 ≤ 3 次点击 |
| 统计口径统一 | 后台/个人页/AI 使用同一指标源 | 同一用户同一周期三处数值一致 |
| 统一应用壳 | 导航、三态、权限、错误边界 | 6 个应用页面均使用统一组件 |
| 安全基线 | 默认口令强提示、密钥外置、敏感操作审计 | 部署检查清单通过；后台写操作 100% 留痕 |
| 可观测最小集 | 指标、日志、告警各一项 | 健康检查 + 关键接口错误率 + 告警通道可用 |
| 交付一致性 | `civ-svc` 进 compose 或明确下线；文档修正 | 全栈冒烟覆盖所有已注册应用 |
| CI 最小流水线 | 构建 + 测试（镜像可后置） | 合并前自动执行并通过 |

**进展（截至 `dc2d5a7` + 2026-12-10 执行）**：CI 已完成（测试/构建门禁，镜像由独立 Release 流水线负责）；安全基线已完成文档与审计脱敏、密钥/口令矩阵；统一应用壳已覆盖 6 个应用并落地三态组件；统计口径已统一（指标字典 + 累计加权/峰值修正）；新手引导已完成；可观测最小集已完成；交付一致性已补齐（civ 进 compose 与 README）。

### 7.2 下一版本做什么

| 事项 | 说明 | 依赖 |
|---|---|---|
| 训练目标与计划 | 周目标、专项训练包、完成度 | 统计口径统一 |
| 复盘对比 | 本局 vs 历史最佳/同水平 | 指标层 |
| 通知中心 | 系统公告、好友、游戏事件统一触达 | I2 |
| 文件能力统一 | 头像/附件/词库导入共用一套 | I1 |
| 个人数据导出 | 对局与统计导出（CSV/JSON） | I6 |
| 运营后台分层 | 平台/内容/数据三条线 | 角色模型 |
| 规则版本与灰度 | 难度/遗传规则可回滚 | I7 |

**进展（截至 `dc2d5a7` + 2026-12-10 执行）**：复盘对比已完成最小闭环（逐局趋势 + 结算页历史/同水平对比，分组报告未做）；后台分层已完成最小闭环（导航按平台/内容/数据分组，三域角色可见范围由 `AdminDomainPolicy` 服务端拦截，数据域只读、角色分配仅超级管理员；更细的审核/客服角色未做）；规则版本与灰度已完成最小闭环（草稿/发布/版本列表/按版本回放模拟/比例+白名单灰度/显式回滚，管理端可设置与关闭灰度，多实例缓存失效已通过 Redis Pub/Sub 广播；游戏运行态配置统一读取已完成，系统参数/配置模板/用户侧配置仍未统一）；训练目标已完成最小闭环（周/月目标 + 设置页入口 + 实时进度，专项训练包未做）；通知中心已完成最小闭环（系统私信/自助表情/系统通知合并列表、通知类型标签、全部已读、确定性去重，并修复自发自收消息无法标记已读的存量缺陷）；文件能力已完成上传契约统一（`FilePolicy` 覆盖头像/IM 附件/词库导入，对象存储未做）；数据导出已完成（T20：`GET /api/v1/export/my-data`，JSON/CSV，登录态鉴权、JSON `schemaVersion=1`、CSV UTF-8 BOM，对局上限 5000）。

### 7.3 中期演进做什么

| 事项 | 说明 |
|---|---|
| 领域模块化 | `game-core` 五域先模块后服务；`chat` 通知独立 |
| AI 适配层 | 多供应商、成本控制、内容安全 |
| 开放能力 | 对外开放读 API + API Key（已完成：`/api/v1/open/**` + scope 校验 + 管理台签发） |
| 增长与运营 | 活动、任务、成长体系；按验证结果决定是否做计费 |
| 多环境与容灾 | 生产级部署、备份恢复、容量评估 |

**已完成基础**：跨服务客户端/安全链/ArchUnit 基类统一、`game-core` 管理端按域拆分、`chat` transport 分层、工作台目录迁移、前端社交/AI/管理端收敛（见 §12）。

### 7.4 明确不做

1. **不做通用 IM/办公套件**：聊天只需服务训练社交，不扩群管理、音视频、电商。
2. **不在当前阶段做多租户 SaaS**：无租户模型与隔离需求证据，提前建设会拖慢主线。
3. **不自研大模型**：AI 只做适配与场景封装。
4. **不把文明树并回核心训练**：要么独立子产品，要么本阶段下线。
5. **不在验证前做复杂计费**：先做运营配置与配额开关，商业模式确认后再上支付。
6. **不为拆而拆微服务**：`game-core` 先模块化，容量与团队规模证明必要后再拆进程。

---

## 8. 分阶段路线图

### 阶段 A：止血（当前 → 可交付）

| 项 | 内容 |
|---|---|
| 阶段目标 | 产品定义、命名、交付一致性、质量门禁到位 |
| 关键任务 | 产品定义一页纸；品牌统一；`civ-svc` 交付决策；文档修正；未用依赖清理；统计口径核查（CI 已完成） |
| 当前进展 | 阶段 A 已完成：CI 门禁、`libs/*` 收敛、`game-core` 管理端/配置拆分、前端社交/AI/管理端收敛、品牌统一（键域 KeyDom）、civ 外置、`API.md` 修正、未用依赖清理、统计口径统一、安全基线与可观测最小集、统一三态组件与首局引导；`pnpm test`（117 用例）、`pnpm run build`、user-svc/admin-svc 测试与 compose 三 profile 校验均通过 |
| 依赖 | 无 |
| 验收标准 | 根 README/`docs/README.md`/compose/网关/前端注册表五处一致；CI 在合并前通过；同一指标三处一致 |
| 不做 | 新功能扩张 |

### 阶段 B：补短板（试运行）

| 项 | 内容 |
|---|---|
| 阶段目标 | 新用户可完成首次训练并获得可理解反馈；上线可观测 |
| 关键任务 | 新手引导；训练目标；复盘对比；通知中心；文件统一；安全基线；指标/日志/告警；用户手册 |
| 依赖 | 阶段 A 的统计口径与 CI |
| 验收标准 | 新用户首局完成率可统计；通知可达；关键接口有错误率面板与告警；安全清单通过 |
| 不做 | 文明树扩张、计费 |

### 阶段 C：建能力（增长前）

| 项 | 内容 |
|---|---|
| 阶段目标 | 运营可配置、规则可灰度、后台可分工、AI 可替换 |
| 关键任务 | 配置域与规则版本；后台三分域；AI 适配层；领域模块化；数据导出与开放读 API |
| 依赖 | 阶段 B 的监控与权限模型 |
| 验收标准 | 规则变更可模拟/灰度/回滚；后台按角色可见；AI 供应商切换不改业务代码 |
| 不做 | 多租户、重型搜索平台 |

### 阶段 D：规模化（增长期，条件触发）

| 项 | 内容 |
|---|---|
| 阶段目标 | 容量、容灾、商业化与生态接入 |
| 关键任务 | 多环境部署与容灾；容量压测；计费/配额（若验证）；开放平台与应用上架流程；增长体系 |
| 依赖 | 阶段 C 的模块化与运营数据 |
| 验收标准 | 压测达标；故障可回滚；商业化指标可度量 |
| 触发条件 | 留存/活跃达到预设阈值，且商业模式确认 |

---

## 9. 任务清单

| # | 任务 | 类型 | 优先级 | 工作量 | 依赖 | 验收标准 |
|---|---|---|---|---|---|---|
| T1 | 输出产品定义一页纸（用户/场景/指标/非目标） | 产品规划 | P0 | S | 无 | 评审通过并纳入 `docs/` |
| T2 | 统一品牌与产品命名 | 产品规划 | P0 | S | T1 | README、应用标题、文档、品牌资源一致 |
| T3 | 修正 `civ-svc` 交付一致性（进 compose 或下线） | 开发 | P0 | S | T1 | 全栈冒烟覆盖所有注册应用 |
| T4 | 修正 `app-64/docs/API.md` 与废弃约定冲突 | 文档 | P0 | S | 无 | 文档与项目规则一致 |
| T5 | 清理前端未使用依赖 | 开发 | P0 | S | 无 | 构建通过、包体下降、无运行时报错 |
| T6 | 建立统计指标字典与唯一事实源 | 成熟度提升 | P0 | M | 无 | 后台/个人/AI 三处同周期数值一致 |
| T7 | 建立 CI 最小流水线（构建/测试/镜像） | 工程效能 | P0 | M | 无 | 合并前自动执行并通过 |
| T8 | 统一前端 App Shell 与三态组件 | 整合 | P0 | M | 无 | 6 个应用接入统一壳 |
| T9 | 安全基线（密钥外置、默认口令、敏感操作审计） | 成熟度提升 | P0 | M | 无 | 安全检查清单通过 |
| T10 | 可观测最小集（指标/日志/告警） | 成熟度提升 | P0 | M | T7 | 关键接口错误率面板与告警可用 |
| T11 | 首次使用引导 | 开发 | P1 | M | T8 | 新账号 3 步完成首局 |
| T12 | 训练目标与计划 | 开发 | P1 | M | T6 | 目标可设置、进度可统计 |
| T13 | 复盘对比（本局 vs 历史/同水平） | 开发 | P1 | M | T6 | 结算页展示对比 |
| T14 | 通知中心（系统/好友/游戏事件） | 整合 | P1 | M | T6 | 统一列表、已读、去重 |
| T15 | 文件能力统一（上传/校验/存储/下载鉴权） | 整合 | P1 | M | T9 | 三处上传共用一套契约 |
| T16 | 配置域与规则版本/灰度 | 整合 | P1 | L | T6 | 规则可模拟、灰度、回滚 |
| T17 | 后台按平台/内容/数据三分域（先导航与权限） | 分离 | P1 | L | T9 | 角色可见范围正确 |
| T18 | `game-core` 五域逻辑模块化 | 分离 | P1 | L | T6 | 包边界与依赖规则通过 ArchUnit |
| T19 | AI 供应商适配层与降级 | 整合 | P2 | M | T6 | 切换供应商不改业务代码 |
| T20 | 个人数据导出与开放读 API | 数据集成 | P2 | M | T6 | 导出格式稳定、鉴权正确 |
| T21 | 文明树外置或下线决策与执行 | 分离 | P1 | M | T1、T3 | 产品主线不含无关入口 |
| T22 | 实验室与生产隔离声明与配置 | 分离 | P1 | S | T1 | 生产默认不引用实验能力 |
| T23 | 用户手册 + 运营手册 + 验收用例集 | 文档 | P1 | M | 阶段 B | 可交付给用户与运营 |
| T24 | 备份/容灾/回滚手册 | 成熟度提升 | P1 | S | T7 | 演练一次通过 |

**进展（截至 `dc2d5a7` + 2026-12-10 执行）**：T1 已完成（`docs/overview/product-definition.md`，命名已确认为「键域（KeyDom）」，工程名保留 superTyping）；T2 已完成（根 `README.md` 标题/简介、产品定义文档统一为键域，工程名作为副标题保留）；T3 已完成（`civ-svc` 进入 compose `civ` profile 与根 README，冒烟脚本移除 civ 默认检查、补齐 auth 健康检查并修正为 9 个服务）；T4 已完成（`API.md` 移除废弃 `db/api.ts` 引用）；T5 已完成（删除 6 个未引用 UI 组件与 `qrcode.d.ts`，移除 9 个依赖 + 1 个 devDep，`pnpm test` 117 用例通过、`pnpm run build` 通过）；T6 已完成（新增 `docs/overview/metrics-dictionary.md`；`user_info.avg_*` 改为历史累计加权、`peakAccuracy` 改为单调峰值、周期汇总改为按场次加权，user-svc 测试通过）；T7 已完成（CI 测试/构建门禁 + `release.yml` 镜像构建推送 GHCR）；T21 已完成（文明树按「外置为独立子产品」执行：启动台隐藏、直链保留、compose 可选 profile）；T8 已完成（统一 App Shell 已覆盖 6 个应用；新增 `PageState` 三态组件并在排行榜/趋势页接入，消除重复 LoadingNote）；T11 已完成（首页新增 `FirstRunGuide`：仅对 0 局账号展示 3 步引导，可跳过并本地记忆，老用户不再打扰）；T9 已完成（新增 `docs/architecture/security-baseline.md`；后台审计请求体/查询串敏感字段脱敏并补测试；密钥与默认口令矩阵、上线检查清单落地；首次登录强制改密已实现：`auth_credential.must_change_password` + JWT claim + 过滤器按白名单拦截，前端引导改密后重新登录取无标记令牌）；T10 已完成（9 个服务暴露 health/metrics/prometheus，新增 compose `observability` profile 与 Prometheus 抓取/最小告警集，2026-12-10 进一步补齐 Loki/Promtail 集中日志、Grafana 总览看板与 `/actuator/loggers` 调级端点，`typingGame/docs/observability.md` 说明指标、日志、看板与排查顺序）；T12 已完成（`training_goal` 表 + `/api/v1/user/training-goals/current` 读写接口，支持自然周/自然月目标与按日统计实时进度，设置页新增目标设置与进度展示，后端单测覆盖加班；专项训练包未做）；T13 已完成（逐局趋势 + 结算页 `GET /api/v1/stats/round-comparison`：本人同模式历史均值/最佳与同水平玩家对比，后端单测覆盖）；T14 已完成（系统私信/自助表情/系统通知合并列表与确定性去重；新增 `notificationType` 与类型标签、`POST /api/v1/messages/system/read-all` 全部已读；修复自发自收消息无法标记已读的存量缺陷）；T15 已完成（`libs/kernel` 新增 `FilePolicy`：文件名清洗、扩展名/MIME 白名单、大小上限、路径越界防护；头像、IM 附件、词库导入三处上传共用同一契约，存储目录与下载鉴权按服务保留；新增 `FilePolicyTest`、`DictionaryFileStoreTest` 与附件上传用例）；T16 已完成（游戏规则灰度/回滚/按版本模拟：`game_rule_config` 新增 `gray_percent`/`gray_user_ids`（V2 迁移），`RuleConfigProvider` 增加按用户解析的 `difficultyFor/geneticFor`，白名单优先、其余按 userId 稳定取模命中，未命中回落 active；新增 `POST /{key}/rollback`、`PUT/DELETE /{key}/gray`、`POST /simulate` 支持 `version` 回放；管理端版本列表可设置/关闭灰度、按版本选择回滚或发布；新增 `RuleConfigServiceTest` 8 用例）；T17 已完成（角色扩展为 `platform_admin`/`content_admin`/`data_admin`；admin-svc 新增 `AdminDomainPolicy` 拦截器，按路径映射三分域、数据域只读、角色分配仅超级管理员；管理台导航按三分域分组并按角色过滤，用户管理支持分配三域角色；新增 `AdminDomainPolicyTest` 8 用例、`adminDomains.test.ts` 6 用例）；T18 已完成（五域逻辑模块化：新增 `GameRecordQueryService`、`UserModelService`、`MonsterDataService`、`StringParentService`、`GameRoundQueryService`、`MonsterCommoConfigService` 等领域门面，`UserModelAdaptLog` 改标量 `gameRecordId`、`MonsterDataRepository` 跨域查询改 native SQL，`CROSS_DOMAIN_REPOSITORY_WHITELIST` 已清空；game-core 全量测试与 ArchitectureTest 通过）；T19 已完成（`AiCompletionProvider` 适配接口 + `AiCompletionGateway` 网关：`ai.llm.provider` 首选、`ai.llm.fallback-providers` 备用，内置 Coze 与 OpenAI 兼容两种实现，任一失败自动切换、全部不可用返回统一降级文案；新增 `AiCompletionGatewayTest` 5 用例、`OpenAiCompatibleProviderTest` 3 用例，ai-svc 全量测试通过）；T20 已完成（个人数据导出：`GET /api/v1/export/my-data?format=json|csv`，导出主体只取登录态、不接受 `userId`；JSON `schemaVersion=1` 含档案/对局/字符统计，CSV 带 UTF-8 BOM 与固定表头；对局上限 5000，非法格式 400、未登录 401；新增 `PersonalDataExportServiceImplTest` 4 用例、前端 `services/export.ts` 与档案页导出入口，`pnpm test` 123 用例、`pnpm run build` 通过）；T22 已完成（实验室与生产隔离：Compose 默认不启动 `lab-svc`，需 `--profile lab`；前端新增 `experimental` 标记与 `VITE_ENABLE_EXPERIMENTS` 开关，生产构建默认不注册 `/apps/lab` 与 `/lab*` 路由、不显示启动台入口；冒烟新增 `-IncludeLab` 可选检查；隔离声明见 `docs/architecture/lab-production-isolation.md`）；T23 已完成（用户手册、运营手册与验收用例集：`docs/guides/user-manual.md`、`operations-manual.md`、`acceptance-cases.md`，覆盖账号、训练闭环、档案、词库、目标、AI、社交、导出、后台权限、隔离与恢复，共 40+ 条可执行用例）；T24 已完成（`docs/guides/backup-and-recovery.md`：MySQL 9 schema 全量备份/恢复、Redis/Nacos 可选备份、应用镜像与数据库变更回滚、季度恢复演练清单与 RPO/RTO 目标；2026-12-11 本机补齐服务层演练记录 §5.2）；阶段 C 增强已完成跨周期对比、AI/排行窗口口径文案、成就分享与专项训练包（`GET /api/v1/stats/training-pack`，设置页 3 节计划可一键应用推荐配置，`StatsServiceImplTest` 9 用例）；开放读 API 与 API Key 已完成（`api_key` 表 + Flyway V2，auth-svc 签发/校验/吊销，网关 `OpenApiKeyFilter` 实时校验 scope 并剥离密钥头，`/api/v1/open/leaderboard` 与 `/api/v1/open/dictionaries` 两个只读端点，后台「开放 API Key」页签；`ApiKeyServiceTest` 7 用例、`OpenApiKeyFilterTest` 7 用例、`OpenApiScopesTest` 2 用例，回滚脚本 `004-api-key-down.sql`）；AI 内容安全已完成（`AiContentSafetyGuard`：输入超过 `ai.safety.max-input-chars` 或命中 `ai.safety.blocked-words` 直接拒绝且不消耗配额，输出命中词替换为 `ai.safety.mask`，日志只记 `userId/conversationId` 与命中事实；环境变量 `AI_SAFETY_BLOCKED_WORDS`/`AI_SAFETY_MAX_INPUT_CHARS`/`AI_SAFETY_MASK`/`AI_SAFETY_ENABLED`；`AiContentSafetyGuardTest` 6 用例、`AiChatServiceImplTest` 增补拒绝路径）；阶段 C 已全部完成，剩余为阶段 D。

---

## 10. 风险与待确认问题

### 10.1 已确认的代码事实（风险）

| 风险 | 影响 | 证据 |
|---|---|---|
| `civ-svc` 独立发布流程未闭环 | 子产品仍随主库构建，独立交付成本高 | 已外置（启动台隐藏、compose `civ` profile、独立库）；仍共用父工程与前端构建 |
| ~~网关限流为单实例内存~~ | 已缓解：默认内存实现已加桶上限与旧窗口淘汰；staging/prod 通过 `GATEWAY_RATE_LIMIT_BACKEND=redis` 使用分布式限流，Redis 故障自动放行 | `api-gateway/config/RateLimitConfig`、`support/limit/RedisRateLimiter` |
| AI 单供应商 | 已支持多供应商配置与自动降级；未配置备用时返回统一文案 | `ai-svc/support/ai/*`、`AI_LLM_PROVIDER`、`AI_LLM_FALLBACK_PROVIDERS`、`AI_OPENAI_*` |
| 默认账号/密钥在文档与 local 配置 | 误部署即安全事件 | `README.md` 第 270-273、382-390 行；已加首次登录强制改密（默认口令账号只能改密），密钥仍需部署时外置 |
| 统计双源 | 报表口径漂移 | 已建 `docs/overview/metrics-dictionary.md`；`user_info.avg_*` 累计口径、周期汇总加权已修正；历史派生数据提供一次性重算脚本 `typingGame/deploy/migrations/005-recompute-user-summary.sql`（2026-12-10 已在 MySQL 8.0.30 临时实例用种子数据验证：幂等、并列取最早 `record_id`、无对局账号不改写、一致性查询 0 行；仍需在目标环境执行并留档） |
| CD 仅到镜像，部署仍手工 | 发布质量依赖人工步骤与记录 | `.github/workflows/release.yml` 只产镜像；部署/回滚按 `docs/guides/deploy-and-release.md` 执行；观测栈需 `--profile observability` 手动开启 |
| 后台仍偏巨石 | 运营流程集中、组件复用成本高 | 17 个 `components/admin/*`、`admin.ts` 约 70 个导出；已按三分域隔离导航与权限，组件仍共用一套壳 |
| 工作台目录归入 `admin-svc` | BFF 与平台配置同服务，边界可能再次模糊 | `admin-svc/controller/WorkbenchAppsController.java`、`RemoteAppCatalogService` |
| ~~`API.md` 仍引用废弃 `db/api.ts`~~ | 已修复：`app-64/docs/API.md` 三处改为 `src/services/<domain>.ts` | `app-64/docs/API.md` |

### 10.2 推测项（需业务确认）

| 问题 | 为什么需要确认 | 当前初步判断 |
|---|---|---|
| 目标用户与核心人群优先级 | 决定功能取舍与路线图 | 优先「希望提升中文打字效率的办公/学生人群」 |
| 商业模式 | 决定是否做计费、配额、开放平台 | 当前更像免费工具 + 未来增值，暂不做支付 |
| 部署形态 | 单机/私有化/多租户决定架构 | 当前证据支持单租户部署 |
| 合规要求 | 是否涉及等保、隐私、未成年人 | 需补充；IM 与用户数据建议至少做隐私政策与注销 |
| 文明树/实验室的战略定位 | 决定外置还是下线 | 建议外置为子产品，不进主线 |
| 团队规模与发布节奏 | 决定拆分粒度与阶段长度 | 未知；路线图按能力依赖排序，不绑定时间 |
| 现有用户量与留存 | 决定阶段 D 是否触发 | 未知；需运营数据 |
| 工作台应用目录的长期归属 | 决定 `admin-svc` 边界是否再调整 | 短期放 `admin-svc` 可接受；若应用生态扩大，建议独立 `workbench-svc` |

### 10.3 信息补充清单

1. 产品负责人对「一句话定位」与「非目标」的确认。
2. 近 30/90 天活跃、留存、首局完成率、次日/7 日留存。
3. 生产/准生产部署环境与 SLA 要求。
4. 是否有教学机构/企业客户（决定多租户与权限模型）。
5. 文明树与实验室的投入产出评估。
6. 安全合规范围（等保级别、隐私政策、数据保留周期）。

---

## 11. 一句话结论

**当前产品仍处于 MVP 后期（综合约 L2，工程效能已达 L3）：经过最近提交与本轮执行，代码级重复、`game-core` 管理端、`chat` 分层、工作台目录与前端社交/AI/管理端结构已明显改善；产品定义、品牌、初始引导与可观测栈（指标/告警/集中日志/Grafana 看板）已补齐。最该整合的三类产品级公共能力中，「文件上传契约」「统计口径」已统一，「配置载体与灰度」已完成最小闭环（草稿/发布/回滚/按版本模拟/比例+白名单灰度）；「后台三分域」已落地（角色可见范围 + 服务端分区拦截 + 数据域只读）；最该继续分离的是「实验室与核心训练进程」（文明树已外置为子产品）；核心域模块化（T18）、AI 供应商适配层与每日配额（T19）、个人数据导出（T20）、实验室生产隔离（T22）、用户/运营手册与验收用例集（T23）、备份/容灾/回滚手册（T24）、跨周期对比、成就分享与专项训练包均已完成；开放读 API 与 API Key（含按密钥限流与每日配额）、AI 内容安全兜底均已完成，阶段 C 收口；阶段 D 已落地多环境镜像发布流水线、容量压测脚本与安全合规基础（Trivy/Dependabot/隐私保留策略、首次登录强制改密），账号注销与数据保留期自动清理均已落地（清理任务默认关闭，需 staging dry-run 验证），剩余为真实环境压测基线、`005` 重算执行、恢复演练，以及外部 AI 审核的生产凭据联调（`ai-svc` 已提供可配置 HTTP 审核适配，默认关闭、失败默认拒绝）。数据库门禁已补真实证据（2026-12-10）：`deploy/verify-migrations.ps1` 在 MySQL 8.0.30 空库实例 9/9 PASS；auth-svc V1→V4 顺序执行与 `006` 回滚在真实库验证通过（`daily_quota` 为 `bigint NOT NULL DEFAULT 0`、回滚后列删除且数据保留）；`005` 重算脚本用种子数据验证幂等与口径正确；备份恢复演练在临时实例完成数据层闭环（9 schema/48 表、逐表校验和 0 差异、恢复 0.66s）；2026-12-11 又在真实进程上完成单机全栈启动与冒烟（8 服务健康、核心读写链路 200、内部接口经网关 404，含强制改密链路，连续两次通过），并完成「由恢复库启动服务」演练（临时 3307 恢复 9 schema/63 表，8 服务健康、冒烟通过、经网关写入只落恢复库、逐表校验和除演练写入外一致），恢复演练不再只覆盖数据层；但容量基线与 staging 正式演练仍需在目标环境执行。**

---

## 12. 变更记录（相对上一版）

| 提交 | 变更 | 对本次评估的影响 |
|---|---|---|
| `dc2d5a7` | 新增 `.github/workflows/ci.yml`，同步项目规则 | 工程效能 L2→L3；移除「无 CI」结论 |
| `3a6a85b` | 新增本文与 `code-structure-integration-plan.md` | 版本规划 L1→L2；文档维度补齐 |
| `d4a6cd7` | 新增工作台文明树应用 | 产品范围继续扩张；S1 风险维持 |
| `6471173` | 趋势页支持逐局序列切换 | 功能完备度提升；复盘「逐局」已补 |
| `db02304` | `PreparePage`/`HomePage` 逻辑下沉并补单测 | 体验与可测性提升 |
| `ace115c` | 前端类型按域拆分 + OpenAPI 评估脚本 | 数据与集成部分改善；类型生成仍未落地 |
| `15fd614` | 管理端统一 `AdminDataTable`/`useAdminQuery` | 后台巨石缓解；I4 部分完成 |
| `514c66f` | 社交服务拆分、`ChatPage` 逻辑下沉 | 前端域边界改善；S5/I6 部分完成 |
| `afe6238` | AI 对话收敛到 `features/aichat` 单内核 | 消除前端 AI 双实现 |
| `b80b282` | `civ-svc` 种子版本化与只读缓存 | 架构改善；S1 定位问题不变 |
| `7dc357a` | 新增 admin 路由一致性护栏 | 安全/工程效能提升 |
| `09ac77f` | 工作台应用目录由 `auth-svc` 迁至 `admin-svc` | 平台边界变化；新增 `admin-svc` 边界风险 |
| `dae40b4` | `chat-svc` 传输层与业务层分离 | S5 部分完成；通知仍未独立 |
| `dcb3794` | `game-core` 管理端与配置服务拆分 + 逐局趋势接口 | 巨石缓解；S3/I7 部分完成 |
| `f211172` | 统一远程用户客户端、安全链与架构测试基类 | 代码级重复收敛；架构 L3 更稳固 |

**本轮执行变化（2026-12-10，未提交）**：品牌统一为「键域（KeyDom）」（根 README、产品定义文档；工程名 superTyping 作副标题保留）；`civ-svc` 按独立子产品落地（`hiddenFromLauncher` 类型与注册表过滤、`CivPage` 标记、compose `profiles: ["civ"]`、冒烟脚本移除 civ 默认检查）；清理 6 个未引用 UI 组件与 `qrcode.d.ts`，移除 9 个依赖 + 1 个 devDep；`app-64/docs/API.md` 移除废弃 `db/api.ts` 引用；新增 `docs/overview/product-definition.md`、`docs/overview/metrics-dictionary.md`、`docs/architecture/security-baseline.md` 与 `typingGame/docs/observability.md`；修正 `user_info` 累计均值/峰值与周期汇总加权口径；后台审计日志对密码/令牌等字段脱敏；各服务暴露 metrics/prometheus 并新增 compose `observability` profile 与最小告警集；新增前端统一三态组件 `PageState` 与首局引导 `FirstRunGuide`；新增训练目标（`training_goal` 表、`GET/PUT /api/v1/user/training-goals/current`、设置页目标设置与进度展示、指标字典登记）；新增结算页复盘对比（`GET /api/v1/stats/round-comparison` + `useRoundComparison`，展示本人同模式历史均值/最佳与同水平玩家均值，失败静默降级）；新增通知中心最小闭环（合并列表确定性去重、`notificationType` 类型标签、`POST /api/v1/messages/system/read-all` 全部已读、修复系统私信无法标记已读的存量缺陷，前后端单测覆盖）；新增 `libs/kernel` `FilePolicy` 统一三处上传契约（头像/IM 附件/词库导入共用文件名清洗、扩展名/MIME 白名单、大小上限与路径越界防护），`ChatFileStore`/`DictionaryFileStore` 路径安全与 `DictionaryTextParser` 白名单收敛到同一规则，新增 `FilePolicyTest`（7 用例）、`DictionaryFileStoreTest`（3 用例）与附件上传 2 用例；新增游戏规则灰度发布与回滚（`game_rule_config` 灰度列 + V2 迁移，`difficultyFor/geneticFor` 按用户路由，回滚/灰度/按版本模拟接口，管理端灰度设置与回滚入口，`RuleConfigServiceTest` 8 用例）；新增后台三分域与角色体系（角色白名单扩展为 `admin`/`platform_admin`/`content_admin`/`data_admin`，admin-svc `AdminDomainPolicy` 按路径映射分区并拦截跨区请求，数据域只读、角色分配仅超级管理员；管理台导航按三分域分组并按角色过滤，用户管理支持分配三域角色；新增 `AdminDomainPolicyTest` 8 用例、`adminDomains.test.ts` 6 用例与 user-svc 角色校验用例）；`pnpm test`（27 文件 / 128 用例）与 `pnpm run build` 通过，kernel、user-svc、admin-svc、game-core-svc、chat-svc 与 dict-svc 后端测试通过，compose 默认与 `--profile civ` 均校验通过；`game-core` 五域门面化与跨域 repository 白名单清空（T18）；AI 供应商适配层与自动降级（T19）；个人数据导出 `GET /api/v1/export/my-data`（T20，JSON `schemaVersion=1` / CSV UTF-8 BOM）；实验室生产隔离（T22，`--profile lab` + `VITE_ENABLE_EXPERIMENTS`）；用户/运营/验收与备份恢复手册（T23/T24，`docs/guides/`）；登录失败锁定（auth-svc Redis 计数，5 次失败冷却 15 分钟，返回 429，Redis 故障放行）；traceId 全链路（网关生成/校验/透传 `X-Trace-Id`，kernel `TraceIdFilter` 写 MDC，各服务日志带 trace）；跨周期对比报告（`GET /api/v1/stats/period-comparison`：本周/本月 vs 上一等长周期，含场次/均速/准确率/错字/最佳积分与 delta，趋势页可切换）；专项训练包（`GET /api/v1/stats/training-pack`：按最近 20 局与易错字符生成 BASELINE/ACCURACY/SPEED/CONSISTENCY 3 节计划，设置页可一键应用推荐配置并跳准备页）；AI 对话与训练摘要标注「最近 20 局」、排行榜标注「历史最佳单局（不限时间）」的窗口口径文案；成就分享（档案页新增「生成成就卡 / 复制成就文案」，Canvas 输出 1080×1440 PNG，纯前端复用已加载档案数据；`achievement-card.test.ts` 3 用例；`StatsServiceImplTest` 9 用例覆盖跨周期与专项包）；AI 每日配额（`AiQuotaGuard` 按 `Asia/Shanghai` 自然日在 Redis 计数，默认 50 次/20000 字符、`<=0` 不限制、超限 429、Redis 故障放行；`GET /api/v1/ai/quota`，AI 页展示今日剩余额度；`AiQuotaGuardTest` 6 用例）；开放读 API 与 API Key（auth-svc `api_key` 表 + Flyway V2，`kd_` 前缀随机密钥仅存 SHA-256 哈希，管理端 `/api/v1/admin/api-keys` 签发/查看/吊销，平台域可读、写操作仅超级管理员；网关 `OpenApiKeyFilter` 对 `/api/v1/open/**` 实时调用 `/api/v1/internal/api-keys/validate`，按路径校验 `leaderboard:read`/`dictionary:read`，通过后删除 `X-API-Key` 再转发，auth-svc 不可用返回 503；开放端点 `GET /api/v1/open/leaderboard`、`GET /api/v1/open/dictionaries`；后台新增「开放 API Key」页签；`ApiKeyServiceTest` 7 用例、`OpenApiKeyFilterTest` 7 用例、`OpenApiScopesTest` 2 用例、`AdminDomainPolicyTest` 增补 API Key 域与超管写校验）；AI 内容安全兜底（`AiContentSafetyGuard`：输入超长/命中违禁词拒绝且不消耗配额，输出命中词替换掩码，日志不记录原文；`ai.safety.*` 支持 `AI_SAFETY_ENABLED`/`AI_SAFETY_BLOCKED_WORDS`/`AI_SAFETY_MAX_INPUT_CHARS`/`AI_SAFETY_MASK`；`AiContentSafetyGuardTest` 6 用例，`AiChatServiceImplTest` 增补内容拒绝路径；运营手册补充 AI 安全配置与「关键词过滤为兜底、需叠加合规审核」的边界说明）；集中日志与看板（新增 `deploy/observability/loki-config.yml` 与 `promtail-config.yml`（Docker 自动发现、按 compose 服务名打 `service` 标签、7 天保留），Grafana 自动装配 Prometheus/Loki 数据源与「键域运维总览」看板（存活/5xx/P95/JVM 堆/网关 429/错误日志），compose `observability` profile 增加 Loki/Promtail/Grafana 并为业务服务配置 json-file 10MB×5 轮转，各服务暴露 `/actuator/loggers` 支持临时调级；`typingGame/docs/observability.md`、运营手册、根 README 与 `docs/README.md` 已同步）；开放 API 调用量统计（auth-svc 校验通过后写 Redis `openapi:usage:<keyId>:<yyyy-MM-dd>`，按 Asia/Shanghai 自然日、保留 8 天、故障降级为 0 不影响鉴权；列表返回 `todayCalls`/`last7dCalls`，新增 `GET /api/v1/internal/admin/api-keys/{id}/usage` 与后台「明细」面板；`ApiKeyUsageTrackerTest` 7 用例；API.md、README、运营手册与本文同步）；多环境部署与镜像流水线（新增 `.github/workflows/release.yml`：手动版本号或 `v*` 标签触发，构建全部后端 jar 与前端 dist，矩阵构建 10 个镜像推送 GHCR；`docker-compose.yml` 镜像参数化为 `IMAGE_PREFIX`/`IMAGE_TAG` 并支持 `IMAGE_PULL_POLICY`，Nacos 鉴权改为可开关并支持客户端账号口令注入；新增 `deploy/env/{staging,prod}.env.example` 与 `docs/guides/deploy-and-release.md`，覆盖发布前置检查、staging/prod 部署、应用/数据库/配置回滚、已知限制与发布记录模板；两份模板与默认栈 `docker compose config` 均通过）；容量压测脚本（`deploy/loadtest/`：k6 只读与结算写链路、待校准阈值、网关限流抬高与数据清理说明）；安全与合规（Trivy 依赖扫描工作流、Dependabot、隐私与数据保留策略文档）；AI 外部审核适配（`HttpContentModerationService`：本地关键词通过后 POST `{text}` 到 `ai.moderation.url`，响应 `{allowed, reason}`，超时独立 1500ms，异常默认拒绝、`fail-open` 仅演练可用；`HttpContentModerationServiceTest` 6 用例与 `AiContentSafetyGuardTest` 增补 3 用例；compose 与 staging/prod env 模板已暴露 `AI_MODERATION_*`）；网关分布式限流（新增 `RateLimiter` 抽象与 Redis Lua `INCR+PEXPIRE` 固定窗口实现，`typing.gateway.rate-limit.backend=redis` 时多实例共享限额，Redis 异常或超时自动放行且不落 key 日志；内存实现增加桶数量上限与旧窗口淘汰；compose 与 staging/prod 模板默认 `GATEWAY_RATE_LIMIT_BACKEND=redis`；新增 `GatewayGuardFilterTest` 5 用例、`RedisRateLimiterTest` 5 用例、`RateLimitConfigTest` 4 用例并扩充 `WindowLimiterTest`；运营手册 §6.8、安全基线、部署限制表与本文同步）；开放 API 按密钥限流与每日配额（网关新增 `openApiRateLimiter`（`typing.gateway.open-api.per-second` / `OPEN_API_PER_SECOND`，默认 20 次/秒），`OpenApiKeyFilter` 在密钥校验前按 SHA-256 摘要限流，超限 429 且不调用 auth-svc、不消耗配额；`api_key.daily_quota`（Flyway `V4__api_key_daily_quota.sql`，回滚 `deploy/migrations/006-api-key-daily-quota-down.sql`，0=不限）由 auth-svc `ApiKeyUsageTracker.tryAcquire` 用 Redis Lua 原子「先判断后自增」，超限返回 429 且不刷新 `last_used_at`，Redis 故障放行；校验响应扩展 `quotaExceeded` 并在网关契约镜像同步；管理端签发表单支持每日配额、列表展示；`OpenApiKeyFilterTest` 10 用例、`ApiKeyUsageTrackerTest` 8 用例、`ApiKeyServiceTest` 10 用例与 `RateLimitConfigTest` 4 用例覆盖；`app-64/docs/API.md`、`typingGame/README.md`、安全基线、运营手册 §6.5/§6.8 与 staging/prod env 模板同步）。

**阶段 D 进展（2026-12-10）**：多环境部署与镜像流水线已完成——新增 `.github/workflows/release.yml`（手动版本号或 `v*` 标签触发，构建全部后端 jar 与前端 dist，矩阵构建 10 个镜像并推送 GHCR，支持 latest 开关），`docker-compose.yml` 镜像改为 `IMAGE_PREFIX`/`IMAGE_TAG` 参数化并支持 `IMAGE_PULL_POLICY`，Nacos 鉴权改为可开关并注入客户端账号口令，新增 `deploy/env/{staging,prod}.env.example` 与 [多环境部署与发布手册](../guides/deploy-and-release.md)（发布前置检查、staging/prod 部署、应用/数据库/配置回滚、已知限制与发布记录模板）；运营手册、`typingGame/README.md` 与文档索引已同步。`docker compose --env-file` 对两份模板与默认栈均校验通过。容量压测脚本已落地：`typingGame/deploy/loadtest/`（k6 `read-path.js` 只读链路、`settle-path.js` 结算写链路，含待校准阈值、网关限流抬高方法与数据隔离/清理说明，仓库不存放压测结果）。安全与合规基础已落地：新增 `.github/workflows/security.yml`（Trivy 扫描依赖，报告进 artifact 与运行摘要；基线清理后把 `exit-code` 提升为 1）、`.github/dependabot.yml`（Maven/pnpm/Actions 每周更新）与 [隐私与数据保留策略](privacy-and-data-retention.md)（个人数据清单、保留期限、用户权利、第三方流向与缺口）；历史派生数据重算脚本 `typingGame/deploy/migrations/005-recompute-user-summary.sql`（按 `game_record` 重算 `user_info` 均值/峰值/最佳成绩，幂等并附一致性校验，运营手册 §6.6 记录执行方式）。首次登录强制改密已落地：`auth_credential.must_change_password`（V3 迁移仅标记已知种子哈希），登录/刷新写入 JWT 声明，`JwtAuthenticationFilter` 对带标记令牌仅放行改密/登出/me/刷新/actuator，改密成功清零并要求重新登录；前端 `ProtectedRoute` 引导至设置页，IM WebSocket 的 `?token=` 回退在握手拦截器同样拒绝带标记令牌。账号注销已落地：`DELETE /api/v1/auth/account`（重输密码 + 用户名确认）由 auth-svc 编排 user/game-core/chat/ai/dict/admin 的幂等内部删除接口，聊天消息在对方会话中匿名化、后台审计日志仅脱敏操作人，最后删除凭证/API Key 并按 userId 吊销全部令牌；清理失败返回 503 且保留账号可重试；设置页新增「注销账号」二次确认区，前端 `services/auth.ts`、`app-64/docs/API.md` 与隐私策略已同步。数据保留期自动清理已落地：game-core/chat/ai/admin 四服务新增 `RetentionCleanupJob` + `RetentionCleanupService`（`@ConditionalOnProperty(retention.cleanup.enabled)`，默认关闭且默认 dry-run），按可配置期限清理过期对局明细/会话/轮次/怪物尝试/模型日志（730 天）、聊天消息与附件（365 天）、通知（90 天）、AI 会话（180 天）与后台审计日志（365 天）；compose 与 `deploy/env/*.env.example` 暴露 `RETENTION_CLEANUP_ENABLED`/`RETENTION_CLEANUP_DRY_RUN`，运营手册 §6.7 记录 staging dry-run 验证与回滚步骤；新增四个 `RetentionCleanupServiceTest`（9 用例，覆盖 dry-run 不删除、正式删除顺序与截止时间口径）。

**数据库门禁实测（2026-12-10，临时 MySQL 8.0.30 实例）**：本机 MySQL 服务不可用、Docker 未运行，改用用户态临时实例（端口 3307，验证后已关闭并删除数据目录）补跑数据库门禁。`deploy/verify-migrations.ps1` 9/9 服务空库迁移 PASS（建表数与脚本声明一致、无跨 schema 外键）；手工按顺序执行 auth-svc V1→V4，确认 `api_key.daily_quota` 为 `bigint NOT NULL DEFAULT 0`、插入未带配额的行取默认 0，执行回滚 `deploy/migrations/006-api-key-daily-quota-down.sql` 后列被删除且 `api_key` 数据行保留；`005-recompute-user-summary.sql` 用种子数据（3 条对局，其中两局总分并列）连续执行两次，重算值符合口径（均值按场次、峰值单调、并列取最早 `record_id`），无对局账号快照不变，两次一致性查询均 0 行。结论：迁移与回滚脚本在真实数据库上可执行且幂等；生产执行仍需备份并留档基线。

**备份恢复演练（2026-12-10，数据层）**：在同一类临时实例上建 9 个 schema + 48 张表并写入种子数据，按手册 §2.1 参数 `mysqldump`（产物 86,055 字节、含 `CREATE DATABASE`、SHA256 留档、0.63s），随后 `DROP DATABASE` 删除全部 schema 模拟误删，再按 §3.1 从 dump 恢复（0.66s）；恢复后 9 个 schema 表数量一致、逐表 `CHECKSUM TABLE` 差异 0，可辨识的 `total_score=500` 对局仍在。结论：备份文件可用、恢复步骤有效；当时受本机未运行服务限制只覆盖数据层，2026-12-11 已在本机补做服务层演练（见下），staging 仍需用目标环境备份复演。

**恢复演练（2026-12-11，数据层 + 服务层，本机）**：在临时 MySQL 8.0.30 实例（3307）上完成由备份启动服务并走通主链路：从 3306 对 9 个 `typing_game_*` schema 执行 `mysqldump --databases --single-transaction`（产物 312,717 字节），按手册恢复到 3307（表数 63 与源库一致，`auth_credential`/`game_record`/`user_info` 等关键表行数一致）；以 `SPRING_PROFILES_ACTIVE=local` + `MYSQL_URL` 指向 3307 对应 schema 启动 gateway 与 7 个业务服务，启动日志显示 Flyway 在 3307 上 `Successfully validated … migrations` 且 `Schema is up to date. No migration necessary.`；8 个服务 `/actuator/health` 全部 200，`deploy/smoke.ps1` 通过（登录、用户配置、训练目标、排行榜、系统词库、游戏规则 200，`/api/v1/internal/users/1` 经网关 404）；经网关 `PUT /api/v1/user/training-goals/current` 写入目标 7 局后，`training_goal` 新行只出现在 3307（3306 无数据），`auth_credential.last_login_at` 与 `user_info.last_login_time` 仅在 3307 更新，证明读写确实落在恢复库；63 张表逐表 `CHECKSUM TABLE` 对比，除这 3 张演练写入表外全部一致。演练后已停止 8 个服务、关闭 3307 并删除临时数据目录与 dump。结论：备份文件可用于「恢复库启动服务 + 主链路通过」，属本机演练证据，不替代 staging 正式演练。

**本地单机全栈启动与冒烟（2026-12-11）**：复用本机 MySQL 8.0.30（3306）、Redis（6379）与外部已运行的 Nacos 2.2.3（8848），以 `local` profile 启动 8 个服务（gateway 8080、user 8081、game-core 8082、ai 8083、chat 8084、admin 8085、dict 8087、auth 8088），全部 `/actuator/health` 返回 200；`deploy/smoke.ps1` 通过：登录、强制改密、用户配置、训练目标、排行榜、系统词库、游戏规则均 200，`/api/v1/internal/users/1` 经网关 404，连续两次执行均通过（验证可重复）。过程中修复冒烟脚本两处缺陷：文件头部重复 BOM 导致 Windows PowerShell 5.1 解析失败；脚本原先直接用默认口令账号访问业务接口，命中 V3「首次登录强制改密」安全拦截返回 403，现改为先走真实改密链路、再用无标记新令牌验证业务接口，并为种子账号新增 `-Username/-Password/-NewPassword` 参数。结论：单机全栈主链路可用，但属本机演练证据，不替代 staging 容量基线。

**规则缓存跨实例失效（2026-12-11）**：补齐 roadmap 登记的「规则灰度只在本实例缓存失效」缺口。game-core 新增 `RuleConfigInvalidationPublisher`（Redis Pub/Sub 频道 `game:rule-config:invalidate`，广播 `difficulty`/`genetic`/`*`）与 `RuleConfigInvalidationConfig`（`RedisMessageListenerContainer` 订阅后调用 `RuleConfigService.evict`）；发布、灰度、关闭灰度、回滚、管理端手动刷新均走 `invalidateEverywhere`：本实例立即失效以保证管理端回显新版本，广播在事务 `afterCommit` 后发出，避免其他实例按未提交快照回填缓存；订阅端只失效不预加载，控制广播风暴。Redis 不可用时广播只告警不阻断管理端操作，其他实例最迟在下次手动刷新或重启时收敛。新增 `RuleConfigInvalidationPublisherTest`（2 用例）并扩充 `RuleConfigServiceTest`（11 用例，覆盖全量失效、未知键忽略、刷新广播），`mvn -o -pl game-core-svc -am test` 92 用例与 `ArchitectureTest` 通过，后端全量 `mvn -o test` 10 个模块 BUILD SUCCESS；以 `local` profile 实际启动 game-core-svc（18.3s，`/game-core-svc/actuator/health` = UP），向 `game:rule-config:invalidate` 发布探针后订阅端记录 `rule invalidation ignored unknown key=probe-check` 且 `PUBLISH` 返回订阅数 1，证明订阅链路真实生效。运营手册 §6.2、部署限制表与 `typingGame/docs/internal-call-map.md` 已同步。

**配置域统一读取（2026-12-11）**：新增 `ModelConfigService`/`ModelConfigSnapshot`（平台常量 → 模式参数 → 用户参数逐级合并；模式行存在但字段为 NULL 时保持 NULL，避免误用默认值改变历史行为；`sources` 标注 USER/MODE/PLATFORM/DEFAULT）与 `EffectiveConfigService`（跨 game/model 域聚合字符类型、模式怪物配置、规则版本与目标准确率），`DifficultyModelServiceImpl` 改为经同一门面取数，行为保持不变。新增 `GET /api/v1/game/config/effective?gameMode=`（登录态、只读，userId 取自认证上下文），首次提供可解释的生效配置视图。新增 7 个单测（分层优先级、缺省回退、脏 JSON 降级、来源标注），game-core 99 用例与 `ArchitectureTest` 通过；本机启动 user/auth/game-core 三服务并登录后调用接口，返回 `gameMode=endless monsterInitNum=3 initDifficulty=0.3 targetAccuracy=0.85`，无模式配置时全部来源为 DEFAULT，验证了三层解析与回退链路。配置本体不缓存以规避多实例不一致，规则缓存仍由 Redis 广播失效；`app-64/docs/API.md` 已登记接口。

**下一步（阶段 D）**：在 staging 执行容量压测与 `005` 重算并留下基线记录；外部 AI 审核完成生产凭据联调（HTTP 适配已落地，默认关闭、失败默认拒绝）；账号注销与数据保留自动清理已完成（清理任务默认关闭，需按运营手册 §6.7 先在 staging dry-run 验证）。恢复演练已在本地临时实例完成数据层与服务层闭环（备份恢复 + 8 服务由恢复库启动 + 冒烟与写链路通过），仍待在 staging 用目标环境备份复演并留档后按季度归档；分布式追踪（Tempo/Jaeger）按需后置（开放 API 按密钥限流与每日配额已完成）。首次登录强制改密已完成（默认口令账号的令牌只放行改密/登出/me/刷新，其余 403；改密后重新登录）。阶段 C 全部完成：T18–T20、T22–T24、登录失败锁定、traceId 全链路、跨周期对比、AI/排行窗口口径文案、成就分享、专项训练包、AI 每日配额、AI 内容安全兜底、开放读 API 与 API Key 均已落地；可观测栈（Prometheus 告警 + Loki/Promtail 集中日志 + Grafana 总览看板 + 日志调级端点）已完成；开放 API 调用量统计（今日/近 7 天 + 按日明细）已完成。

**仍未变化的事实**：游戏运行态配置已统一读取（平台→模式→用户，`GET /api/v1/game/config/effective`）；系统参数/配置模板/用户侧配置载体仍多且未统一读取，模板无版本；规则缓存已支持跨实例失效（Redis Pub/Sub `game:rule-config:invalidate`，事务提交后广播，Redis 故障降级为本实例生效）；文件仅统一契约，存储仍为本地盘、未接对象存储/统一下载入口；备份/容灾/回滚手册已补，本地临时实例已完成数据层与服务层恢复演练，staging 目标环境演练待执行；计费/配额/客服未做；统计双源已建字典，历史派生数据已提供重算脚本（`deploy/migrations/005-recompute-user-summary.sql`，待目标环境执行）。
