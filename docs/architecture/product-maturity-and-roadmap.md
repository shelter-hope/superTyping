# 产品能力与成熟度评估及演进规划（superTyping）

> 评估对象：`superTyping`（前端 `app-64`，后端 `typingGame`）
> 评估方式：基于仓库代码、配置、文档与目录结构的静态诊断，不修改代码
> 文档状态：现状 + 规划
> 最近更新：2026-12-12，含 AI 用量与成本统计、配置域统一读取、遗留规则项与配置模板下线、隐私政策与用户协议页面、双因素认证、细粒度 RBAC、开放接口文档页、AI 本地规则兜底、后端核心链路与用户/认证/实验室/词库/聊天/鉴权多轮补测、内核契约与用户/AI 出入口补测、网关/实验/后台入口补测、game-core 控制器/规则/模型入口补测、词库/鉴权内部入口与 MFA 补测、后端覆盖率门禁上调至 85%（行覆盖率 90.3%）、前端 hooks/contexts 与核心组件渲染级补测、IM 群管理/写信栏/表情面板补测、IM 会话主体/转发/搜索/媒体气泡与 AI 聊天外壳补测、远程应用宿主/旧路由跳转/游戏配置/声效同步/附件对象 URL/加好友弹窗补测、工作台事件总线/应用生命周期/远程清单注册/首页内容契约/toast 订阅/运行时注册护栏与怪兽生成器进化裁剪补测、civ-svc 控制器与种子入口补测、ai-svc 保留清理/内部账号接口与 user-svc 头像存储补测、game-core 规则引擎/对局会话/配置入口与 chat-svc 群聊/已读/IM 通知补测、security 安全链/令牌/吊销与 user-svc 内部用户/训练目标/启动客户端补测、前端 IM 会话/文明树布局/utils 格式化补测、后端覆盖率门禁上调至 87%、安全防线/AI 降级/文明树服务补测（行覆盖率 94.1%，详见 §12 变更记录）
> 结论口径：文中「事实」均可通过所列文件/路径复核；「推测」已单独标注，需业务方确认

---

## 0. 结论先行

- **产品形态已经不是单纯的打字游戏**：核心是「自适应打字训练」，外挂了好友 IM、AI 教练、群体智能实验室、文明树、可插拔工作台与管理后台六类能力。核心训练闭环（准备 → 对局 → 结算 → 统计 → 建议）是闭合的，产品完成度高于普通 MVP。
- **主要短板不在「功能有没有」，而在「产品定义、能力边界与运营化」**：
  1. 产品定义已在一页纸中固化（`docs/overview/product-definition.md`）：目标用户、场景、成功指标、非目标与命名规则齐备；品牌统一为「键域（KeyDom）」，工程名 `superTyping` 仅作技术标识。教学机构与商业化定位仍需业务确认（§10.2）。
  2. 能力边界混杂：文明树（`civ-svc`）与打字训练无业务关系，却已进入网关与前端应用注册表；实验室（`lab-svc`）是实验工具，与生产主链路未隔离；管理后台是 17 个组件、约 70 个接口的「巨石后台」。
  3. 公共能力已完成第一层收敛（2026-12-11）：文件上传三处统一到 `FilePolicy` + `FileStorage`；通知发布统一到 `NotificationService` + 内部发布接口；统计以 `game_records` 为唯一事实源、派生关系登记在指标字典；配置统一为 `EffectiveConfigService` 读取 + `ConfigLayer` 层级契约。剩余为通知独立服务化、对象存储适配与配置载体历史表清理，按容量与运维需要推进，不为拆而拆。
  4. 工程与运营支撑不均：CI 门禁已建立（`.github/workflows/ci.yml`），已有可选 Prometheus + Grafana + Loki 观测栈（指标、告警、集中日志与总览看板）、备份/容灾/回滚手册，以及镜像构建与发布流水线（`release.yml` → GHCR）；分布式追踪已提供可选 Zipkin（默认关闭），但仍无计费/客服，部署执行仍为人工；`civ-svc` 已补入 compose 与根 README，但产品定位仍待决策。
- **近期结构治理已见效（事实）**：`libs/remote` / `libs/security` / `libs/testing` 收敛了跨服务客户端、安全链与 ArchUnit 基类；`game-core` 管理端按域拆分、`GameConfigServiceImpl` 拆为 3 个用例服务；`chat-svc` transport/application 分层；工作台目录迁至 `admin-svc`；前端 `social.ts` 拆为 `friends.ts`/`im.ts`，AI 对话收敛到 `features/aichat`，管理端统一 `AdminDataTable`/`useAdminQuery`，并补齐逐局趋势接口。详见 §12。
- **下一步最该做的三件事**：先固化文案规范与发布制度（已完成，按需执行）；再补容量基线与定期验收回归（补短板）；最后按业务确认推进教学机构/商业化与细粒度权限（建能力）。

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
| 品牌命名 | 已统一为「键域（KeyDom）」：对外文案用键域，工程名 `superTyping` 仅作技术标识 | `README.md`、`docs/overview/product-definition.md` §1、`app-64/src/workbench/apps/typing.tsx` 第 16 行、`docs/brand/keydom-*.svg` |

**判断**：价值主张清晰且有差异化（错字驱动进化），品牌与产品名已收敛；下一步是文案层面的用词与句式一致（规范见 `docs/frontend/ui-redesign.md`「文案规范」）。

### 1.2 目标用户

| 项 | 现状 | 证据 / 说明 |
|---|---|---|
| 显性用户 | 中文输入法用户中希望提升打字速度与准确率的人群 | `app-64/docs/prd.md` 第 9 行「锻炼玩家打字能力」 |
| 用户画像 | 已在一页纸定义 P0/P1/P2 三层：办公/学生、教学机构、竞技极客 | `docs/overview/product-definition.md` §3 |
| 角色模型 | `user` + 超级管理员 + 三域管理员（`platform_admin`/`content_admin`/`data_admin`）+ 客服 `support` + 内容审核 `content_reviewer`；后台按权限点（资源读写）授权，客服/内容审核只读；种子账号 `test` / `admin` | `app-64/src/features/admin/adminDomains.ts`、`admin-svc` `AdminPermission`/`AdminRolePermissions`/`AdminDomainPolicy`；`README.md` 第 382-392 行 |

**判断**：目标用户已分层，P0（办公/学生）与现有核心闭环匹配；P1 教学机构所需的机构/多租户能力仍未建设，属于明确的非目标，需业务确认后再投入。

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

- 核心闭环、社交、AI、实验室、后台均已实现，且有 230 个后端测试套件 / 1422 用例（含每服务 `ArchitectureTest`）与 95 个前端测试文件（782 用例，含 hooks/contexts、核心组件、IM 群管理/写信栏/会话主体、AI 聊天外壳、远程应用宿主、工作台事件总线与生命周期、远程清单注册及运行时注册护栏、怪兽生成器进化/变异、加好友弹窗渲染级测试）；逐局趋势接口与页面已补齐。
- 上线设施部分补齐：已有 CI 门禁（`.github/workflows/ci.yml`，push/PR 执行 `mvn -B test` 与 `pnpm test`/`pnpm run build`），可选 `observability` profile 提供 Prometheus 指标/告警、Loki+Promtail 集中日志与 Grafana 总览看板；已有镜像构建与发布流水线（`release.yml` → GHCR）与 staging/prod 环境模板，但部署执行仍人工；分布式追踪已提供可选 Zipkin（默认关闭）；无计费、多租户、OAuth/邮件/短信能力（`typingGame/**/*.java` 检索无相关实现）；AI 已补按自然日的对话次数/字符配额（Redis 计数）。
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
| AI | 多会话、历史分页、单会话删除、训练摘要、读取真实对局、内容安全兜底（输入违禁词/超长拒绝、输出脱敏）、外部审核适配（HTTP 可配置，默认关闭、失败默认拒绝）、按供应商 token/费用埋点与后台按日聚合 | 审核服务真实账号联调、本地小模型兜底（事实：多供应商适配、每日配额、内容安全、外部审核适配、按供应商 token/费用统计与后台「AI 用量」页已补；仍无生产审核服务凭据） |
| 平台 | 应用清单、远程 iframe 应用、票据代换、开放读 API 与 API Key（scope 授权、哈希存储、实时吊销、按密钥固定窗口限流与每日配额、今日/近 7 天调用量与按日明细、公开开发者文档页） | 应用商店/上架审核、应用与 API 计费（推测） |
| 运营 | 用户/记录/词库/排行/统计/规则/怪物/通知/日志 | 活动/任务/成长体系、客服工单、A/B 实验、内容审核台 |
| 支撑 | JWT、角色与权限点模型（三角色域 + 客服/内容审核只读）、网关限流、内部接口隔离、双因素认证（TOTP + 一次性恢复码，角色可强制）、密钥外置（`AUTH_MFA_ENCRYPTION_KEY`）、Prometheus 告警/Loki 日志/Grafana 看板、可选 Zipkin 分布式追踪 | 权限点编辑界面、隐私合规流程 |

### 2.3 重复 / 分散能力

| 能力 | 重复/分散表现 | 最近变化（截至 `dc2d5a7`） | 证据 |
|---|---|---|---|
| 文件上传与存储 | 三套实现：头像 `/uploads/**`（`user-svc`）、IM 附件（`chat-svc` `ChatAttachmentService`）、词库文件（`dict-svc` `DictionaryFileStore`/`DictionaryTextParser`） | 契约与落盘已统一：三处共用 `libs/kernel` `FilePolicy` + `FileStorage`/`LocalFileStorage`，存储实现可替换对象存储；下载鉴权仍按服务边界保留（头像/词库公开读、IM 走会话 ACL） | 各服务只保留业务元数据与 `FileStorage` 装配 |
| 通知 | 系统通知实体在 `chat-svc`（`SystemNotification`、`NotificationQueryService`），好友事件由 `user-svc` 的 `FriendEventPublisher` 推动，后台发布走 `admin-svc` 代理 | 发布入口已统一：`NotificationService` + `/api/v1/internal/notifications`，后台公告与好友申请共用同一校验/落库；独立通知服务仍未拆 | 类型契约 `NotificationType` 下沉 `libs/kernel`；IM 与通知仍同进程但模块边界清晰 |
| 统计口径 | `game_records` 为唯一原始事实；`CharacterStats`/`KeyConfusion`/`leaderboard_entry` 与 `user_daily_stats`/`user_info` 均为可重算派生 | 指标字典固化事实源与公式；`user_daily_stats` 由 game-core 单向回写，user-svc 只做投影与读取 | `docs/overview/metrics-dictionary.md`、`UserProfileClient.upsertDailyStats` |
| 配置 | 系统参数、游戏规则（草稿/发布/版本/模拟）、用户应用配置、模式配置、怪物配置并行 | 生效配置统一读取（USER→MODE→PLATFORM→DEFAULT）与灰度/回滚已完成；`ConfigLayer` 下沉 `libs/kernel` 作为跨服务层级契约；配置模板下线、遗留规则项转只读 | `EffectiveConfigService`、`ModelConfigService`、`ConfigLayer` |
| 前端应用壳 | 统一 App Shell 已落地（导航/面包屑/权限守卫/错误边界/加载-空-错误三态），6 个应用接入 | 已完成（T8）；仅多语言未做 | `components/workbench-shell/`、`components/common/PageState.tsx`、`workbench/types.ts` |
| 品牌命名 | 已统一为「键域 KeyDom」（README、页面元信息、发布镜像） | 已完成 | 见 §1.1 |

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
| AI 教练 | `ai-svc` 会话/历史/训练摘要 + `AiCompletionGateway`（Coze / OpenAI 兼容双适配）+ `AiQuotaGuard`（按自然日次数/字符配额）+ `AiContentSafetyGuard`（违禁词输入拒绝/输出脱敏）+ `HttpContentModerationService`（外部审核 HTTP 适配，默认关闭、失败默认拒绝）+ `AiUsageRecorder`（按供应商记录 token 与预估费用，后台「AI 用量」按日聚合） | 已可配置切换与失败降级，限制单用户每日用量，具备关键词兜底、可插拔外部审核与成本可见性；供应商未返回 usage 或未配置单价时标注「用量未知/未定价」，不伪造费用；仍无生产审核凭据与本地小模型兜底 | 后续补审核服务真实联调与本地兜底（S7 后续） |
| 实验室 | `lab-svc` 算法目录/预设/运行快照 + `LabPage` | 已标记实验域；默认不启动、前端默认不注册路由（T22） | 保持隔离，后续转正需补权限与容量评估（S2） |
| 文明树 | `civ-svc` 时代/领域/技术节点只读 + `CivPage`（`pixi.js`） | 已按「外置为独立子产品」执行：启动台隐藏、直链保留、compose `civ` profile、根 README 单列 | 后续独立发布与入口（S1 已决策） |
| 工作台平台 | `workbench/registry.ts`、`RemoteAppHost`、`remoteBridge`；应用目录已迁出 `auth-svc`，归 `admin-svc` `RemoteAppCatalogService`/`WorkbenchAppsController` | 平台壳与业务应用仍有耦合；`admin-svc` 同时承担 BFF 与平台目录，边界需固化；应用上架/配额缺失 | 固化平台边界（S8）；上架流程后置 |
| 后台 | `admin-svc` 通用代理 + `AdminPage` + 17 个 `components/admin/*`；导航按三分域分组，`AdminDomainPolicy` 按角色与路径拦截 | 更细的审核/客服工作台与自定义权限未做；后端仍是通用代理 | 三分域已落地（I4/S4 最小闭环） |
| 账号与安全 | `auth-svc` 凭证/JWT/刷新/吊销/票据 + `libs/security` + 网关限流（内存/Redis 双后端）+ 双因素认证（TOTP、一次性恢复码、角色强制）+ 后台权限点模型与客服/内容审核只读角色 | 权限点编辑界面未做；审计已覆盖后台写操作与用户侧敏感操作 | MFA 与细分角色已完成；剩余权限点运维界面 |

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
| 1 | 产品定义 | L3 | L3 | 已输出一页纸 `docs/overview/product-definition.md`：目标用户 P0/P1/P2、核心场景、成功指标、非目标、能力边界与命名规则；品牌统一为「键域（KeyDom）」 | 教学机构与商业化定位待业务确认（§10.2） | 已达成目标；业务确认后更新一页纸 | P0 | S |
| 2 | 功能完备度 | L3 | L4 | 核心链路闭环（准备→对局→结算→统计→建议）；三模式、排行、AI、IM、逐局趋势、历史/同水平对比、个人数据导出、跨周期对比、成就分享、专项训练包、AI 每日配额、AI 内容安全兜底、外部审核适配、AI 用量与成本统计、开放读 API 与 API Key 均已实现 | 生产审核服务凭据未做 | 接入审核服务真实联调（可在阶段 D 后按需） | P2 | M |
| 3 | 能力结构 | L2 | L3 | 代码级重复已由 `libs/remote`/`libs/security`/`libs/testing` 收敛，前端社交拆分、AI 单内核、管理端表格统一、`civ` 已外置；文件/通知/统计/配置四类产品级公共能力已完成契约与模块收敛（`FilePolicy`+`FileStorage`、`NotificationService`、指标字典、`EffectiveConfigService`/`ConfigLayer`） | 通知仍是 IM 进程内模块、对象存储适配与配置历史表清理未做；能力边界需长期守住 | 按容量与运维需要推进通知服务化与对象存储，不为拆而拆 | P0 | L |
| 4 | 用户体验与一致性 | L3 | L3 | 统一 App Shell 覆盖 6 个应用（导航/面包屑/权限守卫/错误边界/三态），管理端统一 `AdminDataTable`/`useAdminQuery`，AI 对话单内核；文案规范已写入 `docs/frontend/ui-redesign.md`（术语、语气、句式模板、标点），并完成一轮全站收敛（「加载中」「请稍后重试」、空态与品牌名） | 仅中文，无 i18n；文案约束仍靠评审 | 已达成目标；英文/多语言按业务需要再评估 | P0 | S |
| 5 | 架构与可扩展性 | L3 | L4 | `libs/kernel` + `libs/security` + `libs/remote` + `libs/testing`；7 包模板、共享 ArchUnit 基类、网关单份路由、远程应用桥；`game-core` 五域逻辑模块化完成（跨域 repository 白名单已清空）；`civ-svc` 已进 compose 并有冒烟覆盖 | `game-core` 五域仍同进程；无事件总线 | 再做物理拆分与异步事件 | P1 | L |
| 6 | 数据与集成 | L2 | L3 | 内部接口 `/api/v1/internal/**` + 网关 404 隔离；新增逐局趋势 API；前端类型按域拆分，OpenAPI 生成完成评估；AI 已加供应商适配层与每日配额；个人数据导出已上线（JSON/CSV）；开放读 API 与 API Key 已上线（`/api/v1/open/**`，哈希存储+scope+实时吊销+按密钥限流与每日配额+调用量统计） | 数据资产平台化仍早期（仅两个只读端点、无计费） | 按需扩展开放端点与对外文档 | P1 | M |
| 7 | 安全与合规 | L2 | L3 | JWT + 权限点化后台角色体系（超级管理员/平台/内容/数据 + 客服/内容审核只读）、`AdminPermission`/`AdminRolePermissions`/`AdminDomainPolicy` 服务端权限点校验、网关限流（内存/Redis 双后端）、内部路径 404、后台写操作审计、账号注销与数据保留期自动清理、对外隐私政策与用户协议页面（`/legal/privacy`、`/legal/terms`）、双因素认证（TOTP + 一次性恢复码、`AUTH_MFA_REQUIRED_ROLES` 可强制、密钥 AES-GCM 密文落库） | 无权限点编辑/审计界面；隐私与协议文本待法务审定；local 配置含默认口令 | 权限模型已分级；完成法务审定并确定联系方式 | P0 | M |
| 8 | 运维与可观测 | L2 | L3 | 有 Actuator 健康/指标/日志调级端点；网关生成并透传 `X-Trace-Id`，各服务写入 MDC、日志带 trace；`observability` profile 含 Prometheus 抓取与 5 条告警、Loki+Promtail 集中日志（7 天保留）、Grafana 自动装配总览看板（存活/5xx/P95/堆/限流/错误日志）；已补备份/容灾/回滚手册；已接可选 Zipkin 分布式追踪（默认关闭，采样率可配） | 容量基线未做；本地临时实例已完成数据层+服务层恢复演练，staging 目标环境待复演 | 补容量压测与基线；staging 复演并归档演练记录 | P0 | M |
| 9 | 交付与文档 | L3 | L4 | 根 README、`docs/README.md` 索引、PRD、API、架构、部署与冒烟脚本齐全；已补用户手册、运营手册、验收用例集与备份/容灾手册；版本号规则、按需发布流程、发布清单与变更日志已写入 `docs/guides/deploy-and-release.md` §2.1/§3.1 | 验收用例已纳入发布清单：每次发布抽测指定用例，用例 ID 与结果写入发布记录模板（`deploy-and-release.md` §3.1/§8）；发布按需、无固定回归节奏属已确认决策 | 保持发布前抽测并归档记录；有固定节奏后再扩展为周期性回归 | P1 | S |
| 10 | 工程效能与团队协作 | L3 | L4 | 已接 CI 门禁（`.github/workflows/ci.yml`：后端 `mvn -B test` + JaCoCo 行覆盖率门禁、前端 `pnpm run test:coverage` + `build`）与镜像发布流水线（`.github/workflows/release.yml` → GHCR）；230 个后端测试套件（1422 用例，行覆盖率 94.1%）、95 个前端测试文件（782 用例，行覆盖率 99.2%）、共享 ArchUnit 基类、管理路由一致性测试；版本号/发布清单/变更日志已制度化（SemVer + GitHub Release） | 部署执行仍人工（已确认暂缓自动化）；无生产/测试环境 | 版本规范已达成；部署自动化待环境就绪后重启 | P0 | M |
| 11 | 商业化/运营支撑 | L1 | L2 | 无计费/套餐/客服；仅有管理后台 CRUD、通知发布与 AI 每日用量配额 | 无法承载增长与运营 | 先做运营配置与活动位；计费按验证结果再定 | P2 | M |
| 12 | 版本规划 | L3 | L3 | 已有本路线图、`code-structure-integration-plan.md`、产品验收用例集与版本化发布；已决策采用标准 SemVer、按需发布（不设固定周期）、里程碑用 MINOR 版本表达，发布清单与变更日志规则落地 | 无固定发布节奏属已确认决策；后续按容量与业务触发阶段 D | 已达成目标；按 §8 触发条件进入阶段 D | P0 | S |

### 3.3 成熟度总评

- 当前综合约 **L2**（可重复但未标准化），但**工程效能已由 L2 升至 L3**：核心玩法、架构与工程质量优于同阶段项目，产品治理与运营支撑仍落后。
- 最成熟的维度：功能完备度（L3）、架构与可扩展性（L3）、交付与文档（L3）、工程效能与团队协作（L3）。
- 最薄弱的维度：商业化/运营支撑（L1）、能力结构（L2）、数据与集成（L2）、运维与可观测（L2，容量基线待做）、用户体验与一致性（L3，仅多语言缺失）、版本规划（L3）。

---

## 4. 当前「不够」的具体表现

### 4.1 功能

1. **新手路径已补最小闭环**：首页对 0 局账号展示 3 步引导（`FirstRunGuide`），可跳过并本地记忆；教程内容仍缺；专项训练包已补（设置页 3 节计划与一键应用）。
2. **训练目标体系已补最小闭环**：支持自然周 / 自然月目标（对局数 + 可选准确率），进度按 `user_daily_stats` 实时聚合；专项训练包已补；打卡、阶段达成仍缺。
3. **复盘对比已补最小闭环**：趋势页支持逐局/聚合切换（`GET /api/v1/stats/round-trend`），结算页新增 `GET /api/v1/stats/round-comparison`，展示本局 vs 本人同模式历史均值/最佳 vs 同水平（准确率 ±5、近 30 天）玩家均值；分组报告仍缺（个人导出已补，见第 4 条）。
4. **个人数据已可携带**：新增 `GET /api/v1/export/my-data?format=json|csv`，以登录态确定导出主体；JSON `schemaVersion=1` 含档案、对局与字符统计，CSV 带 UTF-8 BOM 与固定表头；跨周期对比报告与成就分享已补（成就卡在前端用 Canvas 生成 PNG，并支持复制文字版，无新增后端接口）。
5. **AI 可用性依赖外部配置，但已补本地兜底**：未配置 `AI_LLM_API_KEY` 或供应商全部失败时，不再只回统一降级提示，而是基于训练摘要（近期准确率/速度、易错字符、周错误对比、建议模式）生成确定性本地建议；不虚构摘要外数据、不占用 AI 配额，供应商恢复后自动回到真实回复。

### 4.2 能力结构

1. **文件能力已统一上传契约**：头像、IM 附件、词库导入共用 `FilePolicy` 的清洗、扩展名/MIME、大小与路径安全规则；存储目录、业务元数据与下载鉴权仍按服务边界保留（I1 部分完成，对象存储适配未做）。
2. **通知已补统一入口，但仍寄生在 IM**：通知中心已统一系统通知/系统私信/自助表情的列表、已读与去重（`GET /messages/system`、`POST /messages/system/read-all`），但 `SystemNotification` 仍与消息同服务，生产端事件与独立服务化未做。
3. **统计口径已收敛到单一事实源**：`game_records` 为唯一原始事实，`CharacterStats`/`KeyConfusion`/`leaderboard_entry` 与 `user_daily_stats`/`user_info` 均为可重算派生，指标字典固化公式与派生关系（`docs/overview/metrics-dictionary.md`）；风险转为执行一致性——`005` 重算脚本仍需在目标环境执行并留档，派生回写只允许 game-core 单向写入。
4. **配置载体过多**：系统参数、规则草稿/版本、用户配置、模式配置、怪物配置五套入口；配置模板已于 2026-12-11 下线，遗留 `admin.*` 规则项转只读（详见 §4.2.1）。
5. **后台已按权限点分层**：17 个管理组件仍共用一套壳，但导航按「平台管理 / 内容运营 / 数据分析」分组，页签可见性由权限点（`resource.read`）过滤 + admin-svc 服务端校验双重保证；三域管理员保留原写权限，客服只读用户资料，内容审核只读内容资源，数据域默认只读，角色分配与 API Key 签发/吊销仅超级管理员。
6. **代码级重复已收敛**：4 份 `UserProfileClient`、9 份 `SecurityConfig`、10 份 `ArchitectureTest` 已分别收敛到 `libs/remote`、`libs/security`、`libs/testing`（见 §12）。

### 4.2.1 配置载体清单与收敛方向（2026-12-11）

| 载体 | 当前消费方 | 结论 |
|------|------------|------|
| `game_rule_config` | `RuleConfigService` → 难度/遗传引擎；草稿、版本、灰度、回滚、Redis 失效广播 | 保留，规则唯一事实源 |
| `model_constants` / `model_init_params` / `user_model_params` | `ModelConfigService` → `DifficultyModelServiceImpl` 与生效配置接口 | 保留，已统一读取（平台→模式→用户） |
| `system_monster_commo_configs` / `system_monster_type_configs` / `system_monster_configs` | 怪物速度/长度边界与类型目录 | 保留，平台层 |
| `game_mode_configs` / `user_game_mode_configs` | `id` 用于关联 `game_char_type_configs`；`monster_init_num` / `monster_type_pro` 仅进只读生效视图，玩法怪物数量仍由 `DifficultyEngine` 按规则推导 | 保留为模式/用户层配置载体；已评估**暂不接入玩法**：接入会改变现有怪物数量曲线，需产品侧单独决策后再动 |
| `game_char_type_configs` | `CharacterConfigService` | 保留，用户层 |
| `system_params`（`admin.character_rules` / `admin.movement_rules` / `admin.difficulty_params`） | 仅后台只读核对历史值，玩法**不读取** | 已废弃（2026-12-11）：前端不再提供写入，PATCH 固定返回 409 并提示替代入口（规则引擎 / 怪物公共配置 / 玩家准备页）；不得新增消费方 |
| `config_template` | 无运行时消费方，内容重复已废弃的遗留规则项 | 已下线（2026-12-11）：前端入口与后端端点、实体、仓储移除；`config_template` 表暂留，确认无外部读取后按迁移流程删除 |
| user-svc `user_app_config` | 用户偏好（音效、主题、字号等） | 保留，用户侧唯一事实源 |

**收敛顺序**：① 规则参数后台入口改指向 `game_rule_config` 版本页与怪物/模式配置页（已完成）；② 决定 `config_template` 去留（已决定下线并移除代码，表待后续迁移删除）；③ 评估 `game_mode_configs` 是否进入玩法链路（已完成评估：暂不接入，仅 `id` 关联与只读视图使用，接入需产品决策）。每一步都保持旧接口只读兼容，不做无迁移的存储删除。

### 4.3 体验一致性

1. 统一 App Shell 已覆盖 6 个应用（导航/面包屑/权限守卫/错误边界），`appNav`/`immersive` 作为路由级开关保留；文案规范已建立（`docs/frontend/ui-redesign.md`「文案规范」），多语言仍未做。
2. 加载/空/错误三态已收敛到 `components/common/PageState.tsx`，但仍是规范+评审约束，无 lint/单测强制。
3. 全部中文硬编码，无 i18n 基础，后续扩展英文打字或多语言成本高（事实：无 i18n 依赖/调用）。
4. 品牌名已统一为「键域 KeyDom」；已按文案规范完成一轮收敛（「加载中」「请稍后重试」、空态与欢迎语），新增文案按 `ui-redesign.md` 执行。

### 4.4 数据与集成

1. 开放读 API 与 API Key 已落地：`/api/v1/open/leaderboard`、`/api/v1/open/dictionaries` 由网关统一校验 `X-API-Key` 与 scope，密钥以 SHA-256 哈希存储、创建时明文仅返回一次、吊销实时生效；管理入口在后台「开放 API Key」页签（写操作仅超级管理员）。调用量统计已补：列表返回今日/近 7 天次数，`GET /admin/api-keys/{id}/usage` 提供按日明细，计数在 auth-svc 校验通过后写 Redis 并按自然日保留 8 天，Redis 故障降级为 0 不影响鉴权。按密钥固定窗口限流与每日配额已生效（网关先限流后校验，超限 429；auth-svc `dailyQuota` 每日计数）；对外文档站点已补（公开页 `/developers/open-api`，覆盖认证、端点参数、响应字段、限流配额与错误码，入口在页脚与后台「开放 API Key」页）。
2. 内部服务调用已由 `libs/remote` 统一客户端与 `failOpen/failClosed` 策略，但仍有 5 组 `InternalAdmin` 查询契约分散在各服务。
3. AI 已加供应商适配层（`AiCompletionProvider` + `AiCompletionGateway`，支持 Coze / OpenAI 兼容协议与失败降级），并补每日对话次数/字符配额（`AiQuotaGuard`，Redis 计数、429 拦截、故障放行）与关键词级内容安全兜底（`AiContentSafetyGuard`：输入违禁词/超长拒绝且不扣配额，输出命中词替换为掩码，日志不落原文）；外部审核已提供可配置 HTTP 适配（`ai.moderation.*`，默认关闭、失败默认拒绝）；成本侧已补按供应商记录 token 与预估费用（`ai.llm.pricing` 元/百万 token，未返回 usage 或未配置单价时标注未知/未定价），后台数据域新增「AI 用量」按自然日聚合；仍无生产审核服务凭据与本地小模型兜底（事实：`ai.llm.provider`、`ai.llm.fallback-providers`、`ai.llm.pricing.*`、`ai.quota.*`、`ai.safety.*`、`ai.moderation.*`）。
4. 逐局趋势、个人数据导出（JSON/CSV）与跨周期对比已补；运营侧报表仍集中在后台概览。

### 4.5 安全与合规

1. 角色已从 `user`/`admin` 扩展为 `user` + 超级管理员 + 三域管理员（`platform_admin`/`content_admin`/`data_admin`）+ 客服 `support` + 内容审核 `content_reviewer`；后台授权改为权限点模型（`AdminPermission` 资源读写 + `AdminRolePermissions` 角色映射 + `AdminDomainPolicy` 路径映射），客服与内容审核为只读，角色分配与 API Key 写操作仍仅超级管理员（事实：前后端同构权限点映射，前端页签/按钮过滤 + admin-svc 服务端二次校验）。
   - 双因素认证已实现：TOTP（30 秒、SHA-1、6 位，±1 窗口）+ 8 个一次性恢复码；已启用账号登录走两阶段（5 分钟 `mfa_challenge` 令牌 → `/auth/mfa/login` 校验后换取正式双 token），挑战令牌成功后立即吊销；TOTP 密钥 AES-256-GCM 密文落库（`AUTH_MFA_ENCRYPTION_KEY`），恢复码仅存 BCrypt 哈希、用后即删，`mfa_last_used_step` 拒绝同一步进重放；默认全员可选，`AUTH_MFA_REQUIRED_ROLES` 命中的角色未绑定时令牌带 `mfaEnrollmentRequired`，过滤器仅放行绑定/改密/登出/`me`/刷新/actuator；启用与停用写入用户审计（`MFA_ENABLE`/`MFA_DISABLE`）。前端登录页支持 TOTP/恢复码二次验证，设置页可绑定、查看恢复码、密码 + 验证码停用，强制角色未绑定时 `ProtectedRoute` 引导到设置页。
2. 审计已覆盖后台写操作与用户侧敏感操作：后台写请求由 `AdminProxyController` 自动留痕；改密、账号注销（auth-svc）与个人数据导出（game-core-svc）通过 `POST /api/v1/internal/audit/events` 上报 admin-svc，统一记为 `method=AUDIT`、`path=user:<ACTION>`，成功与失败均留痕，上报失败只告警、不影响用户主流程。
3. 本地默认口令与开发 JWT 密钥写入配置（README 第 270-273、382-390 行），部署需强约束。
4. 隐私政策与用户协议页面已提供（`/legal/privacy`、`/legal/terms`，登录/注册页与页脚可达，内容与实际数据实践一致），当前待法务审定并补充正式联系方式；账号注销、数据导出与保留期自动清理已实现（清理任务默认关闭，需 staging dry-run 验证后开启）。
5. 网关限流已支持 Redis 分布式后端：默认内存固定窗口（桶数量上限、旧窗口自动淘汰），设置 `typing.gateway.rate-limit.backend=redis` 后按 Lua `INCR+PEXPIRE` 原子计数、多实例共享限额，Redis 故障或超时自动放行；compose 与 staging/prod 模板默认 Redis（事实）。

### 4.6 运维与可观测

1. 指标、告警、集中日志与看板已接入：`observability` profile 提供 Prometheus（5 条告警）、Loki+Promtail（容器日志自动发现、7 天保留）、Grafana（数据源与总览看板自动装配）；分布式追踪已接入可选 Zipkin（各服务 Brave 桥接 + Zipkin 上报，默认关闭，`TRACING_ENABLED` 开启、`TRACING_SAMPLE_RATE` 控制采样）；容量基线仍未做。
2. 备份/恢复、容灾与回滚手册已补（`docs/guides/backup-and-recovery.md`，含恢复步骤与季度演练清单）；容量评估仍待做，生产架构描述见 `docs/architecture/production-architecture.md`。
3. 业务规则已具备版本/灰度/回滚，但服务发布仍是全量重启，部署层无灰度与自动回滚。
4. `civ-svc` 已进入 compose，`deploy/smoke.ps1` 已覆盖；默认起栈不含观测组件，需 `--profile observability` 显式开启 Prometheus/Loki/Promtail/Grafana/Zipkin；追踪还需 `TRACING_ENABLED=true` 才会产生 span 上报。

### 4.7 文档与交付

1. `civ-svc` 已在根 README 服务表、`docker-compose.yml` 与冒烟脚本中对齐（本轮已修）。
2. `app-64/docs/API.md` 第 53 行仍称 `src/db/api.ts` 为统一出口，与「`@/db/api` 已废弃」规则冲突。
3. 用户使用手册、运营操作手册与验收用例集已补齐（`docs/guides/user-manual.md`、`operations-manual.md`、`acceptance-cases.md`）。
4. `docs/README.md` 索引较完整；已补产品规划（本文）、代码结构整合计划与 C9 手册/验收分区。

### 4.8 工程效能

1. 已有 CI 门禁（`.github/workflows/ci.yml`，push/PR 触发后端测试与前端测试/构建）与镜像发布流水线（`.github/workflows/release.yml`，构建 10 个镜像推送 GHCR 并归档前端 dist）；部署与回滚仍按 [部署手册](../guides/deploy-and-release.md) 人工执行（事实）。
2. 已有前后端覆盖率门禁：后端 JaCoCo + `typingGame/deploy/check-coverage.ps1`（2026-12-12 多轮补测后实测总行覆盖 94.1%，阈值 87%），前端 `@vitest/coverage-v8`（逻辑层行/语句 ≥ 93%、函数 ≥ 92%，2026-12-12 实测 99.2%/97.96%，阈值随补测只上调），均已接入 CI；本地仍以 `mvn -o test` / `pnpm test` 为准（`AGENTS.md` Gates），覆盖率门禁分别用 `powershell -File typingGame/deploy/check-coverage.ps1` 与 `pnpm run test:coverage` 复现；CI 首次运行需联网解析依赖。依赖漏洞由 `security.yml`（Trivy）报告，当前不阻断合并；Dependabot 每周提 PR。
3. 前端依赖存在疑似未使用项：`video-react`、`qrcode`、`input-otp`、`embla-carousel-react`、`eventsource-parser`、`streamdown`、`react-day-picker`、`vaul` 在 `app-64/src` 检索为 0 引用（事实，检索口径为 `src/**/*.ts,tsx`）。
4. 发布版本号/变更日志规范已补齐：采用标准 SemVer（标签 `vX.Y.Z`、镜像 `X.Y.Z`）、按需发布（不设固定周期）、发布清单与 GitHub Release 变更日志，见 `docs/guides/deploy-and-release.md` §2.1/§3.1/§8。

### 4.9 商业化/运营

1. 无套餐、支付、发票、客服工单（事实：后端检索无 `billing/subscription`；AI 已有每日用量配额，但不属于商业套餐）。
2. 无活动、任务、成长体系、邀请裂变。
3. 无内容审核台与举报处理流程（IM 有拉黑，但无举报）。

### 4.10 版本规划

1. 已有路线图与执行计划（本文 + `code-structure-integration-plan.md`），并补齐产品验收用例集与发布手册；版本号已采用标准 SemVer，发布节奏确认为「按需发布」，变更日志以 GitHub Release 为准，固定周期不再作为缺口；里程碑用 MINOR 版本表达。
2. 历史计划文档已在 `docs/README.md` 的 C4/C8 建立索引（含状态与处置），归档只作追溯依据，现状以本文与各权威文档为准。
3. 范围蔓延风险已收敛：文明树外置为独立子产品（启动台默认隐藏、compose 可选 `civ` profile）；后续新增跨主线能力需先明确入口与隔离方式。

---

## 5. 需要整合的清单

| # | 对象 | 问题 | 整合方式 | 服务的产品目标 | 收益 | 风险 | 优先级 |
|---|---|---|---|---|---|---|---|
| I1 | 文件上传/存储（头像、IM 附件、词库导入） | 三套实现，校验/存储/鉴权标准不一 | 抽 `file` 公共能力：统一上传接口契约、类型/大小白名单、存储适配（本地/对象存储）、下载鉴权；各服务只保留业务元数据 | 体验一致 + 降低重复开发 | 一套安全基线；后续接 CDN/OSS 只改一处 | 迁移期需兼容旧 URL；需处理存量文件 | P1 |
| I2 | 通知（系统公告、好友事件、游戏事件） | 通知埋在 `chat-svc`，来源分散 | 建通知中心：统一通知模型（类型/渠道/已读/去重）、生产端事件、消费端列表；先做模块，稳定后独立服务 | 统一触达 + 运营可配置 | 公告/活动/好友/系统消息一致体验；后台一次发布全端可达 | 与 IM 消息语义混淆；需定义「消息 vs 通知」边界 | P1 |
| I3 | 统计指标（用户日统计 vs 字符统计） | 两服务各存一份聚合，口径可能漂移 | 定义指标字典与唯一事实源：原始事件归 `game-core`，`user-svc` 只读或改为查询；统一日/周/月口径 | 数据可信 + 报表一致 | 后台、个人页、AI 教练使用同一口径 | 需数据回填与对账 | P0 |
| I4 | 管理后台（17 组件 / 70 接口） | 巨石后台，权限与场景未分层 | 按「平台管理 / 内容运营 / 数据分析」三域重组导航与接口分组；引入运营角色 | 运营可分工 + 降低误操作 | 审核、客服、运营各自可用；审计更清晰 | 改动面大，需分步迁移路由 | P1 |
| I5 | 前端应用壳（导航/状态/权限） | 各应用自建，体验不一致 | 抽出统一 App Shell：导航、面包屑、加载/空/错误态、权限守卫、错误边界 | 体验一致 + 接入成本下降 | 新应用接入只写业务页 | 需兼容现有 `appNav`/`immersive` | P0 |
| I6 | API 契约（响应体/分页/错误码） | `ResultMessage` 已统一，但分页字段与错误码各服务自定 | 在 `libs/kernel` 固化分页 DTO、错误码枚举、时间格式；前端统一解析 | 契约稳定 + 联调效率 | 减少前端特殊判断；文档可自动生成 | 存量接口需兼容期 | P1（已完成） |
| I7 | 配置（系统参数/规则/模板/用户配置/怪物配置） | 多套载体，缺少统一读取；游戏规则已版本化并支持灰度 | 建配置域：分层（平台默认 → 模式 → 用户）、统一读取接口、规则版本与灰度发布 | 运营可调 + 风险可控 | 规则变更可回滚、可模拟、可审计 | 配置优先级与缓存一致性 | P1 |
| I8 | AI 供应商 | ~~仅 Coze workflow~~ 已完成适配层（Coze / OpenAI 兼容 + 降级）+ 配额 + 按供应商 token/费用统计 + 本地规则型兜底（2026-12-11） | 补本地兜底 | 降低供应商锁定 | 可切换、可限额、可核算成本；无供应商时仍可给出训练建议 | 生产审核凭据；小模型兜底暂不需要 | P2（适配层/配额/成本统计/本地兜底已完成） |
| I9 | 品牌与命名 | 三套名称 | 统一对外名与代码内标识：确定产品名、应用名、域名/包名映射 | 定位清晰 | 传播一致、降低认知成本 | 改名涉及文档与资源，需一次到位 | P0 |
| I10 | 搜索能力 | 仅 IM 消息搜索 | 暂不建统一搜索平台；先把 `MessageSearchService` 抽为可复用接口，其他域需要时再扩展 | 避免过度设计 | 保留扩展点，不提前建设 | 过早平台化会拖慢主线 | P2 |

**进展（截至 `dc2d5a7` + 2026-12-10 执行）**：I4 部分完成（`AdminDataTable`/`useAdminQuery` 统一，三分域未做）；I5 部分完成（管理端表格、AI 单内核、`ChatPage`/`PreparePage`/`HomePage` 逻辑下沉，应用级壳未统一）；I6 已完成（2026-12-11：`libs/kernel` 新增 `PageResponse<T>` 分页契约与 `ErrorCode` 错误码枚举，全局异常处理与 `BusinessException` 改用枚举；AI 会话/消息分页改用统一契约且 JSON 字段不变；管理端分页响应补 `page/pageSize`，命名列表键保留兼容；前端新增 `src/types/pagination.ts` 的 `PageResult<T>` 并在 AI/管理端类型接入）；I7 部分完成（游戏规则已具备草稿/发布/版本/按版本模拟/比例+白名单灰度/显式回滚，多实例缓存失效已通过 Redis Pub/Sub 广播在提交后失效；游戏运行态配置已统一读取——平台→模式→用户分层解析、来源标注与只读接口，难度投影同步走同一门面；系统参数、用户侧配置载体仍分散，统一读取未全覆盖）；I8 部分完成（供应商适配、每日配额、内容安全、按供应商 token/费用统计与后台按日聚合已完成；本地小模型兜底与生产审核凭据未做）；I1 部分完成（`libs/kernel` `FilePolicy` 统一三处上传契约，对象存储与下载入口统一未做）；I2/I3/I9/I10 相关能力见 §7 与 §9 进展。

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
| S7 | AI 外部依赖 | ~~`ai-svc` 直接依赖 Coze~~ 已通过适配层隔离，失败降级为基于训练摘要的本地规则建议 | 保持 AI 为可替换增强能力 | 主流程不被外部供应商中断 | 本地规则型兜底已实现；小模型兜底暂不需要 | P2（已完成） |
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
| 安全基线 | 默认口令强提示、密钥外置、敏感操作审计（后台写 + 用户改密/注销/导出） | 部署检查清单通过；后台与用户敏感操作 100% 留痕 |
| 可观测最小集 | 指标、日志、告警各一项 | 健康检查 + 关键接口错误率 + 告警通道可用 |
| 交付一致性 | `civ-svc` 进 compose 或明确下线；文档修正 | 全栈冒烟覆盖所有已注册应用 |
| CI 最小流水线 | 构建 + 测试（镜像可后置） | 合并前自动执行并通过 |

**进展（截至 `dc2d5a7` + 2026-12-10 执行）**：CI 已完成（测试/构建门禁，镜像由独立 Release 流水线负责）；安全基线已完成文档与审计脱敏、密钥/口令矩阵，用户侧敏感操作（改密/注销/导出）已统一上报后台审计表（`method=AUDIT`，fail-soft）；统一应用壳已覆盖 6 个应用并落地三态组件；统计口径已统一（指标字典 + 累计加权/峰值修正）；新手引导已完成；可观测最小集已完成；交付一致性已补齐（civ 进 compose 与 README）。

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

**进展（截至 `dc2d5a7` + 2026-12-10 执行）**：复盘对比已完成最小闭环（逐局趋势 + 结算页历史/同水平对比，分组报告未做）；后台分层已完成最小闭环（导航按平台/内容/数据分组，三域角色可见范围由 `AdminDomainPolicy` 服务端拦截，数据域只读、角色分配仅超级管理员；更细的审核/客服角色未做）；规则版本与灰度已完成最小闭环（草稿/发布/版本列表/按版本回放模拟/比例+白名单灰度/显式回滚，管理端可设置与关闭灰度，多实例缓存失效已通过 Redis Pub/Sub 广播；游戏运行态配置统一读取已完成，遗留规则写入与配置模板已下线，用户侧偏好仍由 user-svc `user_app_config` 独立承载）；训练目标已完成最小闭环（周/月目标 + 设置页入口 + 实时进度，专项训练包未做）；通知中心已完成最小闭环（系统私信/自助表情/系统通知合并列表、通知类型标签、全部已读、确定性去重，并修复自发自收消息无法标记已读的存量缺陷）；文件能力已完成上传契约统一（`FilePolicy` 覆盖头像/IM 附件/词库导入，对象存储未做）；数据导出已完成（T20：`GET /api/v1/export/my-data`，JSON/CSV，登录态鉴权、JSON `schemaVersion=1`、CSV UTF-8 BOM，对局上限 5000）。

**配置域下一步（阶段 C 余项）**：按 §4.2.1 顺序收敛——① 已完成后台规则页 `admin.character_rules` / `admin.movement_rules` / `admin.difficulty_params` 废弃（只读 + 409 + 入口指向规则引擎/怪物配置/玩家准备页）；② 已决定 `config_template` 下线并移除前后端代码，表暂留待迁移删除；③ 已完成 `game_mode_configs` 评估：仅 `id` 用于字符配置关联、其余字段只进只读生效视图，暂不接入玩法（接入会改变怪物数量曲线，需产品决策）。游戏运行态统一读取已覆盖 `model_constants` / `model_init_params` / `user_model_params` / `system_monster_*` / `game_mode_configs` / `user_game_mode_configs` / `game_char_type_configs`；新增配置载体必须先登记到 §4.2.1 并说明消费方。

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
| T25 | 文案规范与全站文案收敛 | 体验一致性 | P0 | S | T8 | 规范成文，术语/句式统一，构建与单测通过 |
| T26 | 版本号/发布节奏/发布清单/变更日志 | 交付与版本规划 | P0 | S | T7 | SemVer 成文，按需发布流程与清单可执行 |

**进展（截至 `dc2d5a7` + 2026-12-10 执行）**：T1 已完成（`docs/overview/product-definition.md`，命名已确认为「键域（KeyDom）」，工程名保留 superTyping）；T2 已完成（根 `README.md` 标题/简介、产品定义文档统一为键域，工程名作为副标题保留）；T3 已完成（`civ-svc` 进入 compose `civ` profile 与根 README，冒烟脚本移除 civ 默认检查、补齐 auth 健康检查并修正为 9 个服务）；T4 已完成（`API.md` 移除废弃 `db/api.ts` 引用）；T5 已完成（删除 6 个未引用 UI 组件与 `qrcode.d.ts`，移除 9 个依赖 + 1 个 devDep，`pnpm test` 117 用例通过、`pnpm run build` 通过）；T6 已完成（新增 `docs/overview/metrics-dictionary.md`；`user_info.avg_*` 改为历史累计加权、`peakAccuracy` 改为单调峰值、周期汇总改为按场次加权，user-svc 测试通过）；T7 已完成（CI 测试/构建门禁 + `release.yml` 镜像构建推送 GHCR）；T21 已完成（文明树按「外置为独立子产品」执行：启动台隐藏、直链保留、compose 可选 profile；2026-12-12 起改为正式子产品，启动台常显并进入默认栈）；T8 已完成（统一 App Shell 已覆盖 6 个应用；新增 `PageState` 三态组件并在排行榜/趋势页接入，消除重复 LoadingNote）；T11 已完成（首页新增 `FirstRunGuide`：仅对 0 局账号展示 3 步引导，可跳过并本地记忆，老用户不再打扰）；T9 已完成（新增 `docs/architecture/security-baseline.md`；后台审计请求体/查询串敏感字段脱敏并补测试；密钥与默认口令矩阵、上线检查清单落地；首次登录强制改密已实现：`auth_credential.must_change_password` + JWT claim + 过滤器按白名单拦截，前端引导改密后重新登录取无标记令牌；2026-12-11 补 MFA：`V5__mfa.sql` 新增密钥/恢复码/防重放字段，`TotpService`（RFC 6238）+ `MfaSecretCipher`（AES-GCM）+ `MfaServiceImpl` 提供绑定/启用/停用/登录校验，`LoginServiceImpl` 两阶段登录与挑战令牌吊销，`JwtAuthenticationFilter` 按 `mfaEnrollmentRequired` claim 拦截，前端登录页二次验证与设置页绑定/恢复码/停用，`TotpServiceTest`/`MfaServiceImplTest`/`JwtAuthenticationFilterMfaEnrollmentTest` 等通过）；T10 已完成（9 个服务暴露 health/metrics/prometheus，新增 compose `observability` profile 与 Prometheus 抓取/最小告警集，2026-12-10 进一步补齐 Loki/Promtail 集中日志、Grafana 总览看板与 `/actuator/loggers` 调级端点，`typingGame/docs/observability.md` 说明指标、日志、看板与排查顺序）；T12 已完成（`training_goal` 表 + `/api/v1/user/training-goals/current` 读写接口，支持自然周/自然月目标与按日统计实时进度，设置页新增目标设置与进度展示，后端单测覆盖加班；专项训练包未做）；T13 已完成（逐局趋势 + 结算页 `GET /api/v1/stats/round-comparison`：本人同模式历史均值/最佳与同水平玩家对比，后端单测覆盖）；T14 已完成（系统私信/自助表情/系统通知合并列表与确定性去重；新增 `notificationType` 与类型标签、`POST /api/v1/messages/system/read-all` 全部已读；修复自发自收消息无法标记已读的存量缺陷）；T15 已完成（`libs/kernel` 新增 `FilePolicy`：文件名清洗、扩展名/MIME 白名单、大小上限、路径越界防护；头像、IM 附件、词库导入三处上传共用同一契约，存储目录与下载鉴权按服务保留；新增 `FilePolicyTest`、`DictionaryFileStoreTest` 与附件上传用例）；T16 已完成（游戏规则灰度/回滚/按版本模拟：`game_rule_config` 新增 `gray_percent`/`gray_user_ids`（V2 迁移），`RuleConfigProvider` 增加按用户解析的 `difficultyFor/geneticFor`，白名单优先、其余按 userId 稳定取模命中，未命中回落 active；新增 `POST /{key}/rollback`、`PUT/DELETE /{key}/gray`、`POST /simulate` 支持 `version` 回放；管理端版本列表可设置/关闭灰度、按版本选择回滚或发布；新增 `RuleConfigServiceTest` 8 用例）；T17 已完成（角色扩展为 `platform_admin`/`content_admin`/`data_admin`；admin-svc 新增 `AdminDomainPolicy` 拦截器，按路径映射三分域、数据域只读、角色分配仅超级管理员；管理台导航按三分域分组并按角色过滤，用户管理支持分配三域角色；新增 `AdminDomainPolicyTest` 8 用例、`adminDomains.test.ts` 6 用例）；T18 已完成（五域逻辑模块化：新增 `GameRecordQueryService`、`UserModelService`、`MonsterDataService`、`StringParentService`、`GameRoundQueryService`、`MonsterCommoConfigService` 等领域门面，`UserModelAdaptLog` 改标量 `gameRecordId`、`MonsterDataRepository` 跨域查询改 native SQL，`CROSS_DOMAIN_REPOSITORY_WHITELIST` 已清空；game-core 全量测试与 ArchitectureTest 通过）；T19 已完成（`AiCompletionProvider` 适配接口 + `AiCompletionGateway` 网关：`ai.llm.provider` 首选、`ai.llm.fallback-providers` 备用，内置 Coze 与 OpenAI 兼容两种实现，任一失败自动切换、全部不可用返回统一降级文案；2026-12-11 补 `AiCompletionResult` 用量透传与 `AiUsageRecorder` 成本埋点，后台「AI 用量」按日聚合；`AiCompletionGatewayTest` 5 用例、`OpenAiCompatibleProviderTest` 4 用例、`AiUsageRecorderTest` 6 用例、`AiUsageQueryServiceImplTest` 2 用例，ai-svc 全量测试通过）；T20 已完成（个人数据导出：`GET /api/v1/export/my-data?format=json|csv`，导出主体只取登录态、不接受 `userId`；JSON `schemaVersion=1` 含档案/对局/字符统计，CSV 带 UTF-8 BOM 与固定表头；对局上限 5000，非法格式 400、未登录 401；新增 `PersonalDataExportServiceImplTest` 4 用例、前端 `services/export.ts` 与档案页导出入口，`pnpm test` 123 用例、`pnpm run build` 通过）；T22 已完成（实验室与生产隔离：Compose 默认不启动 `lab-svc`，需 `--profile lab`；前端新增 `experimental` 标记与 `VITE_ENABLE_EXPERIMENTS` 开关，生产构建默认不注册 `/apps/lab` 与 `/lab*` 路由、不显示启动台入口；冒烟新增 `-IncludeLab` 可选检查；隔离声明见 `docs/architecture/lab-production-isolation.md`；2026-12-12 已废止该隔离：实验室与文明树提升为正式子产品，默认栈与启动台常显，`VITE_ENABLE_EXPERIMENTS` 开关删除）；T23 已完成（用户手册、运营手册与验收用例集：`docs/guides/user-manual.md`、`operations-manual.md`、`acceptance-cases.md`，覆盖账号、训练闭环、档案、词库、目标、AI、社交、导出、后台权限、隔离与恢复，共 40+ 条可执行用例）；T24 已完成（`docs/guides/backup-and-recovery.md`：MySQL 9 schema 全量备份/恢复、Redis/Nacos 可选备份、应用镜像与数据库变更回滚、季度恢复演练清单与 RPO/RTO 目标；2026-12-11 本机补齐服务层演练记录 §5.2）；阶段 C 增强已完成跨周期对比、AI/排行窗口口径文案、成就分享与专项训练包（`GET /api/v1/stats/training-pack`，设置页 3 节计划可一键应用推荐配置，`StatsServiceImplTest` 9 用例）；开放读 API 与 API Key 已完成（`api_key` 表 + Flyway V2，auth-svc 签发/校验/吊销，网关 `OpenApiKeyFilter` 实时校验 scope 并剥离密钥头，`/api/v1/open/leaderboard` 与 `/api/v1/open/dictionaries` 两个只读端点，后台「开放 API Key」页签；`ApiKeyServiceTest` 7 用例、`OpenApiKeyFilterTest` 7 用例、`OpenApiScopesTest` 2 用例，回滚脚本 `004-api-key-down.sql`）；AI 内容安全已完成（`AiContentSafetyGuard`：输入超过 `ai.safety.max-input-chars` 或命中 `ai.safety.blocked-words` 直接拒绝且不消耗配额，输出命中词替换为 `ai.safety.mask`，日志只记 `userId/conversationId` 与命中事实；环境变量 `AI_SAFETY_BLOCKED_WORDS`/`AI_SAFETY_MAX_INPUT_CHARS`/`AI_SAFETY_MASK`/`AI_SAFETY_ENABLED`；`AiContentSafetyGuardTest` 6 用例、`AiChatServiceImplTest` 增补拒绝路径）；阶段 C 已全部完成，剩余为阶段 D。2026-12-11 进一步补齐工程效能缺口：后端 JaCoCo 行覆盖率门禁（2026-12-12 六轮补测后实测 85.6%，阈值 80%）、前端逻辑层覆盖率门禁（初始 20%/45%，2026-12-11 多轮补测后上调至 58%/88%）并接入 CI；本地只读/结算写链路压测发现并修复「首次结算并发初始化模型参数」唯一键冲突 500（10 并发 30s 730/730 成功）。至此阶段 A–C 的本地可执行项全部完成，阶段 D 仍按触发条件（留存/活跃达标 + 商业模式确认）与目标环境执行。2026-12-11 另完成 I6 API 契约收口：`libs/kernel` 固化 `PageResponse<T>` 与 `ErrorCode`，AI 会话/消息分页改为统一契约（JSON 字段不变），管理端分页响应补 `page/pageSize` 并保留命名键兼容，前端新增 `PageResult<T>` 类型；接口约定见 `app-64/docs/API.md` §1.5。2026-12-11 另补分布式追踪：所有运行时服务接入 `micrometer-tracing-bridge-brave` + `zipkin-reporter-brave`，`observability` profile 增加 Zipkin，默认关闭、开启后按采样率上报 B3 span；本地无 Docker，运行时联调需在具备 Docker 的环境执行（`TRACING_ENABLED=true docker compose --profile observability up -d`）。2026-12-11 另完成 T25 与 T26：T25 在 `docs/frontend/ui-redesign.md` 新增「文案规范」（产品名与术语表、语气人称、加载/空态/失败句式模板、标点与集中位置），并完成一轮收敛（统一「加载中」「请稍后重试」、表格空态去句号、注册欢迎语改「键域」，`pnpm test` 与 `pnpm run build` 通过）；T26 在 `docs/guides/deploy-and-release.md` 新增 §2.1（SemVer 递增规则、按需发布触发条件、GitHub Release 变更日志）与 §3.1 发布清单，并更新 §8 发布记录模板；版本规划与交付维度按此收口，阶段 D 仍按触发条件执行。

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

**当前产品仍处于 MVP 后期（综合约 L2，工程效能已达 L3）：经过最近提交与本轮执行，代码级重复、`game-core` 管理端、`chat` 分层、工作台目录与前端社交/AI/管理端结构已明显改善；产品定义、品牌、初始引导与可观测栈（指标/告警/集中日志/Grafana 看板）已补齐。最该整合的三类产品级公共能力中，「文件上传契约」「统计口径」已统一，「配置载体与灰度」已完成最小闭环（草稿/发布/回滚/按版本模拟/比例+白名单灰度）；「后台三分域」已落地（角色可见范围 + 服务端分区拦截 + 数据域只读）；最该继续分离的是「实验室与核心训练进程」（文明树已外置为子产品）；核心域模块化（T18）、AI 供应商适配层与每日配额（T19）、个人数据导出（T20）、AI 单会话删除、实验室生产隔离（T22）、用户/运营手册与验收用例集（T23）、备份/容灾/回滚手册（T24）、跨周期对比、成就分享与专项训练包均已完成；开放读 API 与 API Key（含按密钥限流与每日配额）、AI 内容安全兜底均已完成，阶段 C 收口；阶段 D 已落地多环境镜像发布流水线、容量压测脚本与安全合规基础（Trivy/Dependabot/隐私保留策略、首次登录强制改密），账号注销与数据保留期自动清理均已落地（清理任务默认关闭，需 staging dry-run 验证），剩余为真实环境压测基线、`005` 重算执行、恢复演练，以及外部 AI 审核的生产凭据联调（`ai-svc` 已提供可配置 HTTP 审核适配，默认关闭、失败默认拒绝）。数据库门禁已补真实证据（2026-12-10）：`deploy/verify-migrations.ps1` 在 MySQL 8.0.30 空库实例 9/9 PASS；auth-svc V1→V4 顺序执行与 `006` 回滚在真实库验证通过（`daily_quota` 为 `bigint NOT NULL DEFAULT 0`、回滚后列删除且数据保留）；`005` 重算脚本用种子数据验证幂等与口径正确；备份恢复演练在临时实例完成数据层闭环（9 schema/48 表、逐表校验和 0 差异、恢复 0.66s）；2026-12-11 又在真实进程上完成单机全栈启动与冒烟（8 服务健康、核心读写链路 200、内部接口经网关 404，含强制改密链路，连续两次通过），并完成「由恢复库启动服务」演练（临时 3307 恢复 9 schema/63 表，8 服务健康、冒烟通过、经网关写入只落恢复库、逐表校验和除演练写入外一致），恢复演练不再只覆盖数据层；本机另用 JDK 22 工具取得只读容量参考值（100 并发内 0 错误、P95 20–38ms，见 §12），但容量基线与 staging 正式演练仍需在目标环境执行。2026-12-11 进一步收口产品治理：一页纸产品定义（`docs/overview/product-definition.md`）、文案规范与一轮全站收敛、标准 SemVer 与按需发布/发布清单/Release 变更日志均已落地；剩余高优先级为 staging 容量基线（已确认暂缓）与权限点运维界面（RBAC 底座已落地，待运营需要再建）；验收回归已纳入发布清单与发布记录模板（按需发布时抽测留档），开放接口对照文档已补公开页 `/developers/open-api`。**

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

**本轮执行变化（2026-12-10，未提交）**：品牌统一为「键域（KeyDom）」（根 README、产品定义文档；工程名 superTyping 作副标题保留）；`civ-svc` 按独立子产品落地（`hiddenFromLauncher` 类型与注册表过滤、`CivPage` 标记、compose `profiles: ["civ"]`、冒烟脚本移除 civ 默认检查）；清理 6 个未引用 UI 组件与 `qrcode.d.ts`，移除 9 个依赖 + 1 个 devDep；`app-64/docs/API.md` 移除废弃 `db/api.ts` 引用；新增 `docs/overview/product-definition.md`、`docs/overview/metrics-dictionary.md`、`docs/architecture/security-baseline.md` 与 `typingGame/docs/observability.md`；修正 `user_info` 累计均值/峰值与周期汇总加权口径；后台审计日志对密码/令牌等字段脱敏；各服务暴露 metrics/prometheus 并新增 compose `observability` profile 与最小告警集；新增前端统一三态组件 `PageState` 与首局引导 `FirstRunGuide`；新增训练目标（`training_goal` 表、`GET/PUT /api/v1/user/training-goals/current`、设置页目标设置与进度展示、指标字典登记）；新增结算页复盘对比（`GET /api/v1/stats/round-comparison` + `useRoundComparison`，展示本人同模式历史均值/最佳与同水平玩家均值，失败静默降级）；新增通知中心最小闭环（合并列表确定性去重、`notificationType` 类型标签、`POST /api/v1/messages/system/read-all` 全部已读、修复系统私信无法标记已读的存量缺陷，前后端单测覆盖）；新增 `libs/kernel` `FilePolicy` 统一三处上传契约（头像/IM 附件/词库导入共用文件名清洗、扩展名/MIME 白名单、大小上限与路径越界防护），`ChatFileStore`/`DictionaryFileStore` 路径安全与 `DictionaryTextParser` 白名单收敛到同一规则，新增 `FilePolicyTest`（7 用例）、`DictionaryFileStoreTest`（3 用例）与附件上传 2 用例；新增游戏规则灰度发布与回滚（`game_rule_config` 灰度列 + V2 迁移，`difficultyFor/geneticFor` 按用户路由，回滚/灰度/按版本模拟接口，管理端灰度设置与回滚入口，`RuleConfigServiceTest` 8 用例）；新增后台三分域与角色体系（角色白名单扩展为 `admin`/`platform_admin`/`content_admin`/`data_admin`，admin-svc `AdminDomainPolicy` 按路径映射分区并拦截跨区请求，数据域只读、角色分配仅超级管理员；管理台导航按三分域分组并按角色过滤，用户管理支持分配三域角色；新增 `AdminDomainPolicyTest` 8 用例、`adminDomains.test.ts` 6 用例与 user-svc 角色校验用例）；`pnpm test`（27 文件 / 128 用例）与 `pnpm run build` 通过，kernel、user-svc、admin-svc、game-core-svc、chat-svc 与 dict-svc 后端测试通过，compose 默认与 `--profile civ` 均校验通过；`game-core` 五域门面化与跨域 repository 白名单清空（T18）；AI 供应商适配层与自动降级（T19）；个人数据导出 `GET /api/v1/export/my-data`（T20，JSON `schemaVersion=1` / CSV UTF-8 BOM）；实验室生产隔离（T22，`--profile lab` + `VITE_ENABLE_EXPERIMENTS`；2026-12-12 已废止，实验室与文明树转为正式子产品并进入默认栈与启动台）；用户/运营/验收与备份恢复手册（T23/T24，`docs/guides/`）；登录失败锁定（auth-svc Redis 计数，5 次失败冷却 15 分钟，返回 429，Redis 故障放行）；traceId 全链路（网关生成/校验/透传 `X-Trace-Id`，kernel `TraceIdFilter` 写 MDC，各服务日志带 trace）；跨周期对比报告（`GET /api/v1/stats/period-comparison`：本周/本月 vs 上一等长周期，含场次/均速/准确率/错字/最佳积分与 delta，趋势页可切换）；专项训练包（`GET /api/v1/stats/training-pack`：按最近 20 局与易错字符生成 BASELINE/ACCURACY/SPEED/CONSISTENCY 3 节计划，设置页可一键应用推荐配置并跳准备页）；AI 对话与训练摘要标注「最近 20 局」、排行榜标注「历史最佳单局（不限时间）」的窗口口径文案；成就分享（档案页新增「生成成就卡 / 复制成就文案」，Canvas 输出 1080×1440 PNG，纯前端复用已加载档案数据；`achievement-card.test.ts` 3 用例；`StatsServiceImplTest` 9 用例覆盖跨周期与专项包）；AI 每日配额（`AiQuotaGuard` 按 `Asia/Shanghai` 自然日在 Redis 计数，默认 50 次/20000 字符、`<=0` 不限制、超限 429、Redis 故障放行；`GET /api/v1/ai/quota`，AI 页展示今日剩余额度；`AiQuotaGuardTest` 6 用例）；开放读 API 与 API Key（auth-svc `api_key` 表 + Flyway V2，`kd_` 前缀随机密钥仅存 SHA-256 哈希，管理端 `/api/v1/admin/api-keys` 签发/查看/吊销，平台域可读、写操作仅超级管理员；网关 `OpenApiKeyFilter` 对 `/api/v1/open/**` 实时调用 `/api/v1/internal/api-keys/validate`，按路径校验 `leaderboard:read`/`dictionary:read`，通过后删除 `X-API-Key` 再转发，auth-svc 不可用返回 503；开放端点 `GET /api/v1/open/leaderboard`、`GET /api/v1/open/dictionaries`；后台新增「开放 API Key」页签；`ApiKeyServiceTest` 7 用例、`OpenApiKeyFilterTest` 7 用例、`OpenApiScopesTest` 2 用例、`AdminDomainPolicyTest` 增补 API Key 域与超管写校验）；AI 内容安全兜底（`AiContentSafetyGuard`：输入超长/命中违禁词拒绝且不消耗配额，输出命中词替换掩码，日志不记录原文；`ai.safety.*` 支持 `AI_SAFETY_ENABLED`/`AI_SAFETY_BLOCKED_WORDS`/`AI_SAFETY_MAX_INPUT_CHARS`/`AI_SAFETY_MASK`；`AiContentSafetyGuardTest` 6 用例，`AiChatServiceImplTest` 增补内容拒绝路径；运营手册补充 AI 安全配置与「关键词过滤为兜底、需叠加合规审核」的边界说明）；集中日志与看板（新增 `deploy/observability/loki-config.yml` 与 `promtail-config.yml`（Docker 自动发现、按 compose 服务名打 `service` 标签、7 天保留），Grafana 自动装配 Prometheus/Loki 数据源与「键域运维总览」看板（存活/5xx/P95/JVM 堆/网关 429/错误日志），compose `observability` profile 增加 Loki/Promtail/Grafana 并为业务服务配置 json-file 10MB×5 轮转，各服务暴露 `/actuator/loggers` 支持临时调级；`typingGame/docs/observability.md`、运营手册、根 README 与 `docs/README.md` 已同步）；开放 API 调用量统计（auth-svc 校验通过后写 Redis `openapi:usage:<keyId>:<yyyy-MM-dd>`，按 Asia/Shanghai 自然日、保留 8 天、故障降级为 0 不影响鉴权；列表返回 `todayCalls`/`last7dCalls`，新增 `GET /api/v1/internal/admin/api-keys/{id}/usage` 与后台「明细」面板；`ApiKeyUsageTrackerTest` 7 用例；API.md、README、运营手册与本文同步）；多环境部署与镜像流水线（新增 `.github/workflows/release.yml`：手动版本号或 `v*` 标签触发，构建全部后端 jar 与前端 dist，矩阵构建 10 个镜像推送 GHCR；`docker-compose.yml` 镜像参数化为 `IMAGE_PREFIX`/`IMAGE_TAG` 并支持 `IMAGE_PULL_POLICY`，Nacos 鉴权改为可开关并支持客户端账号口令注入；新增 `deploy/env/{staging,prod}.env.example` 与 `docs/guides/deploy-and-release.md`，覆盖发布前置检查、staging/prod 部署、应用/数据库/配置回滚、已知限制与发布记录模板；两份模板与默认栈 `docker compose config` 均通过）；容量压测脚本（`deploy/loadtest/`：k6 只读与结算写链路、待校准阈值、网关限流抬高与数据清理说明）；安全与合规（Trivy 依赖扫描工作流、Dependabot、隐私与数据保留策略文档）；AI 外部审核适配（`HttpContentModerationService`：本地关键词通过后 POST `{text}` 到 `ai.moderation.url`，响应 `{allowed, reason}`，超时独立 1500ms，异常默认拒绝、`fail-open` 仅演练可用；`HttpContentModerationServiceTest` 6 用例与 `AiContentSafetyGuardTest` 增补 3 用例；compose 与 staging/prod env 模板已暴露 `AI_MODERATION_*`）；网关分布式限流（新增 `RateLimiter` 抽象与 Redis Lua `INCR+PEXPIRE` 固定窗口实现，`typing.gateway.rate-limit.backend=redis` 时多实例共享限额，Redis 异常或超时自动放行且不落 key 日志；内存实现增加桶数量上限与旧窗口淘汰；compose 与 staging/prod 模板默认 `GATEWAY_RATE_LIMIT_BACKEND=redis`；新增 `GatewayGuardFilterTest` 5 用例、`RedisRateLimiterTest` 5 用例、`RateLimitConfigTest` 4 用例并扩充 `WindowLimiterTest`；运营手册 §6.8、安全基线、部署限制表与本文同步）；开放 API 按密钥限流与每日配额（网关新增 `openApiRateLimiter`（`typing.gateway.open-api.per-second` / `OPEN_API_PER_SECOND`，默认 20 次/秒），`OpenApiKeyFilter` 在密钥校验前按 SHA-256 摘要限流，超限 429 且不调用 auth-svc、不消耗配额；`api_key.daily_quota`（Flyway `V4__api_key_daily_quota.sql`，回滚 `deploy/migrations/006-api-key-daily-quota-down.sql`，0=不限）由 auth-svc `ApiKeyUsageTracker.tryAcquire` 用 Redis Lua 原子「先判断后自增」，超限返回 429 且不刷新 `last_used_at`，Redis 故障放行；校验响应扩展 `quotaExceeded` 并在网关契约镜像同步；管理端签发表单支持每日配额、列表展示；`OpenApiKeyFilterTest` 10 用例、`ApiKeyUsageTrackerTest` 8 用例、`ApiKeyServiceTest` 10 用例与 `RateLimitConfigTest` 4 用例覆盖；`app-64/docs/API.md`、`typingGame/README.md`、安全基线、运营手册 §6.5/§6.8 与 staging/prod env 模板同步）。

**阶段 D 进展（2026-12-10）**：多环境部署与镜像流水线已完成——新增 `.github/workflows/release.yml`（手动版本号或 `v*` 标签触发，构建全部后端 jar 与前端 dist，矩阵构建 10 个镜像并推送 GHCR，支持 latest 开关），`docker-compose.yml` 镜像改为 `IMAGE_PREFIX`/`IMAGE_TAG` 参数化并支持 `IMAGE_PULL_POLICY`，Nacos 鉴权改为可开关并注入客户端账号口令，新增 `deploy/env/{staging,prod}.env.example` 与 [多环境部署与发布手册](../guides/deploy-and-release.md)（发布前置检查、staging/prod 部署、应用/数据库/配置回滚、已知限制与发布记录模板）；运营手册、`typingGame/README.md` 与文档索引已同步。`docker compose --env-file` 对两份模板与默认栈均校验通过。容量压测脚本已落地：`typingGame/deploy/loadtest/`（k6 `read-path.js` 只读链路、`settle-path.js` 结算写链路，含待校准阈值、网关限流抬高方法与数据隔离/清理说明，仓库不存放压测结果）。安全与合规基础已落地：新增 `.github/workflows/security.yml`（Trivy 扫描依赖，报告进 artifact 与运行摘要；基线清理后把 `exit-code` 提升为 1）、`.github/dependabot.yml`（Maven/pnpm/Actions 每周更新）与 [隐私与数据保留策略](privacy-and-data-retention.md)（个人数据清单、保留期限、用户权利、第三方流向与缺口）；历史派生数据重算脚本 `typingGame/deploy/migrations/005-recompute-user-summary.sql`（按 `game_record` 重算 `user_info` 均值/峰值/最佳成绩，幂等并附一致性校验，运营手册 §6.6 记录执行方式）。首次登录强制改密已落地：`auth_credential.must_change_password`（V3 迁移仅标记已知种子哈希），登录/刷新写入 JWT 声明，`JwtAuthenticationFilter` 对带标记令牌仅放行改密/登出/me/刷新/actuator，改密成功清零并要求重新登录；前端 `ProtectedRoute` 引导至设置页，IM WebSocket 的 `?token=` 回退在握手拦截器同样拒绝带标记令牌。账号注销已落地：`DELETE /api/v1/auth/account`（重输密码 + 用户名确认）由 auth-svc 编排 user/game-core/chat/ai/dict/admin 的幂等内部删除接口，聊天消息在对方会话中匿名化、后台审计日志仅脱敏操作人，最后删除凭证/API Key 并按 userId 吊销全部令牌；清理失败返回 503 且保留账号可重试；设置页新增「注销账号」二次确认区，前端 `services/auth.ts`、`app-64/docs/API.md` 与隐私策略已同步。数据保留期自动清理已落地：game-core/chat/ai/admin 四服务新增 `RetentionCleanupJob` + `RetentionCleanupService`（`@ConditionalOnProperty(retention.cleanup.enabled)`，默认关闭且默认 dry-run），按可配置期限清理过期对局明细/会话/轮次/怪物尝试/模型日志（730 天）、聊天消息与附件（365 天）、通知（90 天）、AI 会话（180 天）与后台审计日志（365 天）；compose 与 `deploy/env/*.env.example` 暴露 `RETENTION_CLEANUP_ENABLED`/`RETENTION_CLEANUP_DRY_RUN`，运营手册 §6.7 记录 staging dry-run 验证与回滚步骤；新增四个 `RetentionCleanupServiceTest`（9 用例，覆盖 dry-run 不删除、正式删除顺序与截止时间口径）。

**数据库门禁实测（2026-12-10，临时 MySQL 8.0.30 实例）**：本机 MySQL 服务不可用、Docker 未运行，改用用户态临时实例（端口 3307，验证后已关闭并删除数据目录）补跑数据库门禁。`deploy/verify-migrations.ps1` 9/9 服务空库迁移 PASS（建表数与脚本声明一致、无跨 schema 外键）；手工按顺序执行 auth-svc V1→V4，确认 `api_key.daily_quota` 为 `bigint NOT NULL DEFAULT 0`、插入未带配额的行取默认 0，执行回滚 `deploy/migrations/006-api-key-daily-quota-down.sql` 后列被删除且 `api_key` 数据行保留；`005-recompute-user-summary.sql` 用种子数据（3 条对局，其中两局总分并列）连续执行两次，重算值符合口径（均值按场次、峰值单调、并列取最早 `record_id`），无对局账号快照不变，两次一致性查询均 0 行。结论：迁移与回滚脚本在真实数据库上可执行且幂等；生产执行仍需备份并留档基线。

**备份恢复演练（2026-12-10，数据层）**：在同一类临时实例上建 9 个 schema + 48 张表并写入种子数据，按手册 §2.1 参数 `mysqldump`（产物 86,055 字节、含 `CREATE DATABASE`、SHA256 留档、0.63s），随后 `DROP DATABASE` 删除全部 schema 模拟误删，再按 §3.1 从 dump 恢复（0.66s）；恢复后 9 个 schema 表数量一致、逐表 `CHECKSUM TABLE` 差异 0，可辨识的 `total_score=500` 对局仍在。结论：备份文件可用、恢复步骤有效；当时受本机未运行服务限制只覆盖数据层，2026-12-11 已在本机补做服务层演练（见下），staging 仍需用目标环境备份复演。

**恢复演练（2026-12-11，数据层 + 服务层，本机）**：在临时 MySQL 8.0.30 实例（3307）上完成由备份启动服务并走通主链路：从 3306 对 9 个 `typing_game_*` schema 执行 `mysqldump --databases --single-transaction`（产物 312,717 字节），按手册恢复到 3307（表数 63 与源库一致，`auth_credential`/`game_record`/`user_info` 等关键表行数一致）；以 `SPRING_PROFILES_ACTIVE=local` + `MYSQL_URL` 指向 3307 对应 schema 启动 gateway 与 7 个业务服务，启动日志显示 Flyway 在 3307 上 `Successfully validated … migrations` 且 `Schema is up to date. No migration necessary.`；8 个服务 `/actuator/health` 全部 200，`deploy/smoke.ps1` 通过（登录、用户配置、训练目标、排行榜、系统词库、游戏规则 200，`/api/v1/internal/users/1` 经网关 404）；经网关 `PUT /api/v1/user/training-goals/current` 写入目标 7 局后，`training_goal` 新行只出现在 3307（3306 无数据），`auth_credential.last_login_at` 与 `user_info.last_login_time` 仅在 3307 更新，证明读写确实落在恢复库；63 张表逐表 `CHECKSUM TABLE` 对比，除这 3 张演练写入表外全部一致。演练后已停止 8 个服务、关闭 3307 并删除临时数据目录与 dump。结论：备份文件可用于「恢复库启动服务 + 主链路通过」，属本机演练证据，不替代 staging 正式演练。

**本地单机全栈启动与冒烟（2026-12-11）**：复用本机 MySQL 8.0.30（3306）、Redis（6379）与外部已运行的 Nacos 2.2.3（8848），以 `local` profile 启动 8 个服务（gateway 8080、user 8081、game-core 8082、ai 8083、chat 8084、admin 8085、dict 8087、auth 8088），全部 `/actuator/health` 返回 200；`deploy/smoke.ps1` 通过：登录、强制改密、用户配置、训练目标、排行榜、系统词库、游戏规则均 200，`/api/v1/internal/users/1` 经网关 404，连续两次执行均通过（验证可重复）。过程中修复冒烟脚本两处缺陷：文件头部重复 BOM 导致 Windows PowerShell 5.1 解析失败；脚本原先直接用默认口令账号访问业务接口，命中 V3「首次登录强制改密」安全拦截返回 403，现改为先走真实改密链路、再用无标记新令牌验证业务接口，并为种子账号新增 `-Username/-Password/-NewPassword` 参数。结论：单机全栈主链路可用，但属本机演练证据，不替代 staging 容量基线。

**配置域统一读取与载体收敛（2026-12-11）**：新增 `GET /api/v1/game/config/effective`（`EffectiveConfigService`，按 USER→MODE→PLATFORM→DEFAULT 解析并标注来源，不做缓存），`DifficultyModelServiceImpl` 改走 `ModelConfigService` 快照；`system_params` 的 `admin.character_rules` / `admin.movement_rules` / `admin.difficulty_params` 转只读（PATCH 固定 409 并提示规则引擎/怪物配置/玩家准备页），`config_template` 前后端接口与实体/仓储下线（表暂留待迁移删除），`game_mode_configs` 评估后暂不接入玩法。验证：后端全量 `mvn -o test` 10 模块 BUILD SUCCESS（game-core 99 用例含 `ArchitectureTest`）；前端 `pnpm test` 27 文件 / 131 用例通过、`pnpm run build` 通过。

**规则缓存跨实例失效（2026-12-11）**：补齐 roadmap 登记的「规则灰度只在本实例缓存失效」缺口。game-core 新增 `RuleConfigInvalidationPublisher`（Redis Pub/Sub 频道 `game:rule-config:invalidate`，广播 `difficulty`/`genetic`/`*`）与 `RuleConfigInvalidationConfig`（`RedisMessageListenerContainer` 订阅后调用 `RuleConfigService.evict`）；发布、灰度、关闭灰度、回滚、管理端手动刷新均走 `invalidateEverywhere`：本实例立即失效以保证管理端回显新版本，广播在事务 `afterCommit` 后发出，避免其他实例按未提交快照回填缓存；订阅端只失效不预加载，控制广播风暴。Redis 不可用时广播只告警不阻断管理端操作，其他实例最迟在下次手动刷新或重启时收敛。新增 `RuleConfigInvalidationPublisherTest`（2 用例）并扩充 `RuleConfigServiceTest`（11 用例，覆盖全量失效、未知键忽略、刷新广播），`mvn -o -pl game-core-svc -am test` 92 用例与 `ArchitectureTest` 通过，后端全量 `mvn -o test` 10 个模块 BUILD SUCCESS；以 `local` profile 实际启动 game-core-svc（18.3s，`/game-core-svc/actuator/health` = UP），向 `game:rule-config:invalidate` 发布探针后订阅端记录 `rule invalidation ignored unknown key=probe-check` 且 `PUBLISH` 返回订阅数 1，证明订阅链路真实生效。运营手册 §6.2、部署限制表与 `typingGame/docs/internal-call-map.md` 已同步。

**文案规范与收敛（T25，2026-12-11）**：在 `docs/frontend/ui-redesign.md` 新增「文案规范」：产品名与术语表（键域/对局/结算/怪物/错字/准确率/词库/专项训练/工作台）、语气与人称（统一「你」）、加载/空态/失败/无权限/未登录句式模板、标点与按钮写法、通用文案集中位置。同步完成一轮收敛：`LoadingState` 与各页加载文案统一为「加载中」，「请稍后再试」统一为「请稍后重试」，`AdminDataTable` 空态去句号，注册欢迎语由「打字进化游戏」改为「键域」，退出提示统一为「下次训练见。」。验证：`pnpm test` 与 `pnpm run build` 通过。

**版本与发布制度（T26，2026-12-11）**：在 `docs/guides/deploy-and-release.md` 新增 §2.1「版本号与发布节奏」：标准 SemVer 递增规则（MAJOR/MINOR/PATCH 与预发布）、按需发布触发条件、版本号唯一来源与镜像不可覆盖规则、GitHub Release 作为唯一变更日志；新增 §3.1 发布清单（CI、迁移、staging 验收、备份、环境变量、回滚与观测）；§8 发布记录模板增加「变更日志」字段。决策：不设固定发布周期，不另建手写 CHANGELOG。

**配置域统一读取（2026-12-11）**：新增 `ModelConfigService`/`ModelConfigSnapshot`（平台常量 → 模式参数 → 用户参数逐级合并；模式行存在但字段为 NULL 时保持 NULL，避免误用默认值改变历史行为；`sources` 标注 USER/MODE/PLATFORM/DEFAULT）与 `EffectiveConfigService`（跨 game/model 域聚合字符类型、模式怪物配置、规则版本与目标准确率），`DifficultyModelServiceImpl` 改为经同一门面取数，行为保持不变。新增 `GET /api/v1/game/config/effective?gameMode=`（登录态、只读，userId 取自认证上下文），首次提供可解释的生效配置视图。新增 7 个单测（分层优先级、缺省回退、脏 JSON 降级、来源标注），game-core 99 用例与 `ArchitectureTest` 通过；本机启动 user/auth/game-core 三服务并登录后调用接口，返回 `gameMode=endless monsterInitNum=3 initDifficulty=0.3 targetAccuracy=0.85`，无模式配置时全部来源为 DEFAULT，验证了三层解析与回退链路。配置本体不缓存以规避多实例不一致，规则缓存仍由 Redis 广播失效；`app-64/docs/API.md` 已登记接口。

**AI 用量与成本统计（2026-12-11）**：补齐 I8「成本统计需额外埋点」。ai-svc 新增 `ai_usage_record`（Flyway V2：user_id/conversation_id/provider/model/input_tokens/output_tokens/estimated_cost/served/create_time + 时间与供应商索引）；`AiCompletionProvider` 返回 `AiCompletionResult`（内容 + 实际供应商/模型 + usage），OpenAI 兼容适配读取 `usage.prompt_tokens/completion_tokens`，Coze 工作流未暴露 usage 时保持 null，网关兜底记 `provider=none, served=false`；`AiUsageRecorder` 用独立事务落库（失败只告警，不阻断回复），按 `ai.llm.pricing.<provider>`（元/百万 token）预估费用，未返回 usage 或单价未配置/为 0 时费用为 null，标注「用量未知/未定价」而非伪造 0 元；新增内部接口 `GET /api/v1/internal/admin/ai-usage?days=7`（夹到 1–90 天，按自然日+供应商+模型聚合调用数/降级数/未知用量/未定价/输入输出 token/预估费用，`Asia/Shanghai` 口径），admin-svc 路由到 ai-svc 并归数据分析域；后台新增「AI 用量」页签（7/30 天切换、概览卡片与明细表，空态/错误/刷新齐全）。新增 `AiUsageRecorderTest` 6 用例、`AiUsageQueryServiceImplTest` 2 用例，扩充 `AiChatServiceImplTest`（断言成功对话按实际结果埋点）、`AiCompletionGatewayTest`、`OpenAiCompatibleProviderTest`、`AdminRoutesTest`、`AdminDomainPolicyTest` 与 `adminDomains.test.ts`；ai-svc 全量测试通过，前端 `pnpm test` 27 文件 / 131 用例与 `pnpm run build` 通过。`AI_OPENAI_INPUT_PRICE_PER_MILLION` 等 4 个单价变量已加入 staging/prod env 模板与 application-local/dev，`app-64/docs/API.md` 与数据库设计说明已同步。

**隐私政策与用户协议页面与 AI 会话删除（2026-12-11）**：新增公开页面 `/legal/privacy` 与 `/legal/terms`（`app-64/src/pages/LegalPage.tsx`，按路径切换文本），内容覆盖收集范围、用途、第三方（AI/审核）、保留期限、用户权利（导出/更正/注销/模式切换/删除会话）与未成年人说明；同步补齐单会话删除能力：ai-svc 新增 `DELETE /api/v1/ai/conversations/{conversationId}`（仅本人，服务层先删消息再删会话，非本人/不存在 404），AI 聊天左侧栏新增删除按钮与二次确认，失败提示且不改动列表；新增 `AiChatServiceImplTest` 两条用例（本人删除顺序、越权拒绝），`app-64/docs/API.md` 与隐私策略 §3 已同步；登录页、注册页与页脚补充协议链接，注册/登录增加同意提示；页脚品牌由「实验台」统一为「键域工作台 / © 键域 KeyDom」。文本依据 `docs/architecture/privacy-and-data-retention.md`，正式对外前仍需法务审定并补联系方式。

**平台化四类公共能力（2026-12-11）**：按用户确认范围（文件上传、通知、统计、配置）完成公共契约与模块收敛，不新增独立服务。文件：`libs/kernel` 新增 `FileStorage`/`LocalFileStorage`（UUID 命名、复用 `FilePolicy` 路径防护、删除失败只告警），头像（`AvatarFileStore`）、IM 附件（`ChatFileStore`）、词库导入（`DictionaryFileStore`）三处改为统一存储适配，下载鉴权仍按各服务边界保留；新增 `LocalFileStorageTest` 5 用例。通知：`NotificationType` 与 `NotificationPublishDTO` 下沉 `libs/kernel`，`chat-svc` 新增 `NotificationService` 统一校验/类型归一/落库，新增内部发布接口 `POST /api/v1/internal/notifications`（仅服务间，网关 404）与 `NotificationRemoteClient`（失败只告警）；后台公告与好友申请共用该入口，好友申请通知属旁路不影响关系落库；新增 `NotificationServiceTest` 4 用例并同步内部调用地图。配置：`ConfigLayer` 下沉 `libs/kernel` 作为跨服务层级契约，生效配置读取与灰度/回滚保持既有行为。统计：核对并确认 `game_records` 为唯一原始事实，`user_daily_stats`/`user_info` 为 game-core 单向回写的可重算投影，指标字典已固化公式与派生关系；本轮不需要再建独立统计服务。

**双因素认证（MFA，2026-12-11）**：补齐 T9 剩余安全项。数据库：`auth-svc` 新增 `V5__mfa.sql`，`auth_credential` 增加 `mfa_enabled`/`mfa_secret`/`mfa_recovery_codes`/`mfa_enabled_at`/`mfa_last_used_step`，回滚脚本 `deploy/migrations/007-mfa-down.sql`。算法与存储：`TotpService` 手写 Base32 + HMAC-SHA1（30 秒、6 位、±1 窗口，无新增依赖）、`MfaSecretCipher` 用 AES-256-GCM 加密密钥（`AUTH_MFA_ENCRYPTION_KEY`，未配置时由 JWT 密钥派生并 WARN）、恢复码 8 个且仅存 BCrypt 哈希、用后即删、`mfa_last_used_step` 拒绝同一步进重放。链路：登录密码通过后若已启用 MFA 只返回 5 分钟 `mfa_challenge` 令牌，`POST /auth/mfa/login` 校验 TOTP/恢复码后换取正式双 token 并立即吊销挑战令牌；`AUTH_MFA_REQUIRED_ROLES` 命中的角色未绑定时令牌带 `mfaEnrollmentRequired`，`JwtAuthenticationFilter` 仅放行绑定/改密/登出/`me`/刷新/actuator；启用与停用写 `MFA_ENABLE`/`MFA_DISABLE` 审计。前端：登录页两步登录与恢复码切换，设置页绑定（密钥/otpauth）、恢复码一次性展示、密码 + 验证码停用，强制角色由 `ProtectedRoute` 引导绑定。验证：`TotpServiceTest`（含 RFC 6238 向量）、`MfaServiceImplTest`、`JwtAuthenticationFilterMfaEnrollmentTest`、`JwtTokenProviderClaimsTest` 通过，`mvn -o -pl auth-svc -am test` 通过；前端 `pnpm test`（136 用例）与 `pnpm run build` 通过；`app-64/docs/API.md` 与安全基线已同步。

**细粒度 RBAC 与只读角色（2026-12-11）**：将后台从「三分域硬编码」升级为权限点模型。后端：`admin-svc` 新增 `AdminPermission`（资源读/写权限点）与 `AdminRolePermissions`（admin 全量、platform_admin 平台读写但无 API Key 写、content_admin 内容读写、data_admin 数据只读、support 仅用户读取、content_reviewer 仅内容读取），`AdminDomainPolicy` 路径表登记每类接口的读/写权限点并对数据域写操作与未登记写路径拒绝；权限点变更不需要改 Controller。角色白名单扩展 `support`/`content_reviewer`（`JwtTokenProvider` 与 user-svc 角色校验同步）。前端：`adminDomains.ts` 维护同构的权限点与页签映射，页签按读权限过滤，客服只显示用户管理，内容审核只显示内容页签；用户管理、怪物、词库、公告、规则组件新增 `readOnly` 只读态（隐藏或禁用写操作），并提示只读角色。安全边界：角色分配与 API Key 签发/吊销仍仅超级管理员，前端过滤不作为授权依据，服务端始终二次校验。验证：`AdminDomainPolicyTest` 覆盖客服/内容审核允许与拒绝路径、未知路径兜底与超级管理员判定；`mvn -o -pl admin-svc -am test`、`mvn -o -pl user-svc -am test`、前端 `pnpm test` 与 `pnpm run build` 通过。

**开放接口开发者文档页（2026-12-11）**：补齐 §4.4「仍缺对外文档站点」缺口。新增公开页面 `/developers/open-api`（`app-64/src/pages/DeveloperDocsPage.tsx`，`requireAuth=false`），内容覆盖统一响应结构、API Key 签发与 scope（`leaderboard:read`/`dictionary:read`）、`X-API-Key` 认证、两个开放端点的参数/响应字段/示例、单密钥限流（默认 20 次/秒）与每日配额、401/403/404/429/503 错误语义；沿用既有法务页的公开页版式，页脚新增「开放接口」入口，管理后台「开放 API Key」页新增「查看接口文档」链接。文档内容与网关 `OpenApiKeyFilter`/`OpenApiScopes` 和两个开放控制器保持一致，接口变更时同页更新；`app-64/docs/API.md` §14 已互链。验证：`pnpm test` 与 `pnpm run build` 通过。

**AI 本地规则兜底（2026-12-11）**：厂商网关全部不可用时，`AiChatServiceImpl` 以 `completion.served()` 区分真实回复与降级，降级改用新增的 `LocalTrainingAdvice`（`ai-svc/support/ai`）基于训练摘要拼装确定性建议：近期准确率/速度、前 5 个易错字符、周错误对比、建议模式映射；摘要为空时给通用起步建议。本地建议不调用外部服务、不写入 AI 配额（`recordUsage` 仅在真实供应商承接时执行），仍走输出脱敏与用量埋点（provider=`none`，计入降级）。新增 `LocalTrainingAdviceTest` 4 用例；`AiChatServiceImplTest` 新增降级用例后共 7 用例。验证：`mvn -o -pl ai-svc -am test` 通过。

**词库服务单元测试补强（2026-12-11）**：针对 §10 指出的 dict-svc 低覆盖，新增 `DictionaryServiceImplTest`（7 用例：上传校验、解析落库与计数、默认文件名、读文件失败包装、归属校验删除、列表委派）与 `DictionaryAdminServiceImplTest`（18 用例：默认值与必填、部分更新、启停、删除级联、导入计数、难度收敛到 1–5、CSV 引号转义、自定义词库可见性）。验证：`mvn -o -pl dict-svc -am test` 通过；全量 `mvn -o test` 为 107 套件 / 548 用例，0 失败 0 错误。

**前端游戏与头像逻辑补测（2026-12-11）**：新增 `game/DataAnalyzer`（14 用例：字符类型累计、易错字符排序、长度分布、错误率、模型趋势、定向变异、长度钳制、怪物类型累计占比）、`game/AdaptiveSystem`（16 用例：间隔门控、四档准确率调速/刷怪、上下限、字符统计与易错排序、报告建议、导入导出）、`lib/avatars`（9 用例：identicon 确定性、预设/历史 DiceBear/相对路径解析、显示名回退）；`vitest.config.ts` 覆盖率阈值由 20%/45% 上调至 28%/56%，锁定补测收益。验证：`pnpm test` 38 文件 / 219 用例通过，`pnpm run test:coverage` 逻辑层行/语句 30.26%、函数 59.27%，`pnpm run build` 通过。

**文档追溯与范围收敛（2026-12-11）**：`docs/README.md` C8 补录会话历史恢复存档，连同 C4 的两份全栈排查记录，`docs/archive/*` 全部文件均有索引与处置状态；路线图 §4.10 更新为「追溯关系已建立」，并将文明树外置（启动台隐藏 + 可选 `civ` profile）后的范围蔓延风险标记为已收敛。

**怪物生成算法补测（2026-12-11）**：新增 `game/MonsterGenerator` 10 用例（权重分型、类型速度/大小、坐标与自增 id、空池回退、长度钳制、配置热更新、进化历史仅取已消灭、父本切片重组、易错字符定向变异）；覆盖率阈值由 28%/56% 上调至 30%/58%。验证：`pnpm test` 39 文件 / 229 用例通过，`pnpm run test:coverage` 32.13%/61.27%，`pnpm run build` 通过。

**音效与墨色契约补测（2026-12-11）**：新增 `game/SoundSystem` 13 用例（上下文创建/失败自动禁用/webkit 前缀、命中/消灭/错误/回避/结束/轮次/连击参数、音量钳制、开关复用、销毁幂等）与 `game/inkPalette` 3 用例（色板值、四类怪兽颜色标签唯一、字体回退）；阈值由 30%/58% 上调至 32%/60%。验证：`pnpm test` 41 文件 / 245 用例通过，`pnpm run test:coverage` 33.87%/62.56%，`pnpm run build` 通过。

**IM 长连接补测（2026-12-11）**：新增 `services/imSocket` 13 用例（无 token 直接 closed、票据握手、取票失败续期重试、续期失败回退 token 直连、引用计数共享、收发与非法 JSON、关闭退避翻倍、第三次重连前续期、心跳 PING 与半开断连、PONG 复位、异步握手期间释放作废连接）；文件行覆盖 99.38%。阈值由 32%/60% 上调至 34%/62%。验证：`pnpm test` 42 文件 / 258 用例通过，`pnpm run test:coverage` 35.59%/64.45%，`pnpm run build` 通过。

**怪兽实体补测（2026-12-11）**：新增 `game/Monster` 14 用例（类型初始化与回避率、进化溯源参数、移动与贴近停顿、激射距离、锁定输入与消灭、回避概率、长度/类型/时间/准确率得分、玩家与怪兽碰撞、推开向量、小怪与爆发计时、`toJSON` 快照）；文件行覆盖 100%。阈值由 34%/62% 上调至 36%/64%。验证：`pnpm test` 43 文件 / 272 用例通过，`pnpm run test:coverage` 38.05%/65.98%，`pnpm run build` 通过。

**游戏引擎补测（2026-12-11）**：新增 `game/GameEngine` 15 用例（生命周期与暂停恢复、销毁、生成间隔补怪与上限、后端下发怪物、全灭进轮、正确/错误统计与连击、击杀计分与历史、按键混淆聚合、回避记录、进度计算、轮次参数应用、碰撞结束、限时倒计时、生存模式提速）；文件行覆盖 84.73%。阈值由 36%/64% 上调至 42%/69%。验证：`pnpm test` 44 文件 / 287 用例通过，`pnpm run test:coverage` 43.79%/71%，`pnpm run build` 通过。

**服务层契约补测（2026-12-11）**：新增 `services/stats` 11 用例与 `services/game` 14 用例，覆盖路径、方法、查询参数、默认值、空数据降级与失败透传；两文件行覆盖均达 100%。阈值由 42%/69% 上调至 44%/72%。验证：`pnpm test` 46 文件 / 312 用例通过，`pnpm run test:coverage` 46%/73.29%，`pnpm run build` 通过。

**游戏引擎与实验室/文明树补测（2026-12-11）**：扩充 `game/GameEngine` 至 22 用例（新增空文案回退、`setRoundMonsters` 覆盖后续轮次与队列非空参数应用、ATTACKER 定时分裂/爆发与空字符池回退、怪兽重叠推开与边界钳制、生成位置冲突重试、SMART 双向吸引、键盘释放/移除监听/只读访问器），文件行覆盖由 84.73% 提升至 100%；扩充 `features/lab/plugins` 至 13 用例（ACO 完成整轮回路与城市点绘制、PSO 粒子数不匹配与最优刷新、遗传/PSO/鸟群绘制、`labRegistry` 四插件与鸟群创建/推进/指针），新增 `features/civ/camera` 3 组用例（向量工具与零向量、球坐标定位、近裁剪面返回 null、俯仰退化右向量回退、聚焦缩放与俯仰钳制）、`features/auth/roles` 2 用例（角色白名单与后台/超管判定）。阈值由 58%/88% 上调至 60%/90%。验证：`pnpm test` 63 文件 / 530 用例通过，`pnpm run test:coverage` 逻辑层行/语句 61.55%、函数 92.58%、分支 91.15%，`pnpm run build` 通过；CI 步骤名与 `vitest.config.ts` 注释同步。

**服务层与传输层补测（2026-12-11）**：新增 `services/ai`（训练摘要、同步对话长超时与可选会话、配额空值、会话/消息分页默认值与删除）、`services/lab`（算法/预设/实验快照全链路、管理端条件查询与空条件、快照另存为预设）、`services/friends`（列表空兜底、搜索、申请去空格与空白转 undefined、申请处理、拉黑/取消）、`services/civ`、`services/dictionary`（FormData 字段与长超时、默认不公开、空列表兜底）、`services/export`、`services/user`（资料/头像上传、配置、音效、训练目标空值与 PUT）、`services/workbench`（清单空兜底、签票、票据交换）共 8 个契约测试文件；扩充 `services/auth` 至 23 用例（登录/注册昵称兜底、MFA 挑战与启用/停用、注销参数、账号注销、改密严格布尔、WS 票据）；新增 `db/client` 31 用例（资源地址归一、请求拦截器公开端点与 Bearer、统一 code 校验、Blob JSON 错误解包、HTTP 状态文案、401 刷新单飞成功/失败清理、网络与 CORS 提示、刷新token写回）；新增 `game/InputHandler` 13 用例（输入键判定、锁定最底部目标、命中/错误/回避事件、Tab 解锁、Shift/Caps 大小写、中英文切换与缓冲发射、reset）；扩充 `features/game/utils/gameRuntime` 至 15 用例（字符池全开关与回退、推荐词去空白、引擎/自适应/出怪配置）；新增 `features/im/stickers`、`notificationTypes`、`attachmentBlob`（object URL 下载与释放、空文件名兜底、下载失败不建链接）。另扩充 `hooks/use-toast` 至 9 用例（reducer 四种动作、单条上限、去重窗口、更新/关闭动作）。阈值由 49%/76% 上调至 58%/88%。验证：`pnpm test` 61 文件 / 510 用例通过，`pnpm run test:coverage` 逻辑层行 59.58%、函数 88.96%，`pnpm run build` 通过。

**IM 与管理端服务契约补测（2026-12-11）**：新增 `services/im` 20 用例（会话/游标历史、好友消息 beforeId 与 offset 分支、已读/免打扰、转发、搜索与上下文定位、表情包 CRUD 与排序、单聊/群聊发送选项合并、群管理、附件 FormData 与超时、撤回/通知已读、系统消息全读兜底）与 `services/admin` 32 用例（API Key、系统/自定义词库、排行榜与字符统计、按键混淆、每日统计与快照、好友关系与聊天、用户列表分页与空结果兜底、概览全 null 兜底、通知发布计数兜底、对局记录、模型适配日志、AI 用量、怪物配置、规则读取/草稿/发布/灰度/回滚/仿真参数拼装、配置补丁）；两文件行覆盖均达 100%。另扩充 `features/profile/achievement-card` 至 10 用例（画布尺寸与指标、长昵称截断、排名占位、签名折行与三行省略、Canvas 不支持抛错、PNG 下载命名与空 Blob 失败），覆盖由 12.67% 提升至接近全量。阈值由 44%/72% 上调至 49%/76%。验证：`pnpm test` 48 文件 / 371 用例通过，`pnpm run test:coverage` 逻辑层行 53.18%、函数 79.71%，`pnpm run build` 通过。

**后端核心域补测与缺陷修复（2026-12-11）**：新增 game-core 五个服务单测——`GameRecordServiceImplTest` 21 用例（入参边界与数量上限、模式映射、准确率/时长派生、怪物默认值、派生服务编排与资料缺失降级、分页/模式路由、归属越权）、`GameRecordPostProcessServiceImplTest` 13 用例（每日统计回写、结算难度优先与引擎回落、自适应日志与脏数据保护、父代字符串挑选/上限/覆盖、词库练习聚合）、`NextRoundServiceImplTest` 10 用例（会话校验、计划落库与幂等回放、损坏载荷重算、上轮难度透传、代际演化触发条件、怪物类型分桶、序列化失败）、`LeaderboardServiceImplTest` 15 用例（全局/周期/我的排名、客户端旧模式兼容查询、关键字检索、最佳成绩首次写入/同分覆盖/高分不回退）、`EndlessAdaptiveWordSourceStrategyTest` 11 用例（字符类型池、数量与长度夹取、父本解析、跨局进化确定性与回退补词）。五文件行覆盖分别为 99.5%、98.7%、98.7%、99.0%、95.9%。测试暴露并修复两个真实缺陷：① 结算后处理在 `accuracyRatio` 与 `avgAccuracy` 同时为空时，三元表达式混用 `double/Double` 触发隐式拆箱 NPE；② 历史轮次计划载荷损坏重算后，响应仍携带旧的 `planVersion`，现回填新版本。后端全量 `mvn -o test` 112 套件 / 618 用例 0 失败，`check-coverage.ps1` 总行覆盖率由 45.5% 升至 55.7%（5471/9831），门禁阈值由 43% 上调至 50%，CI 同步。

**后端服务层补测与门禁缺陷修复（2026-12-12）**：新增五个服务测试类共 77 用例——`DifficultyModelServiceImplTest` 10 用例（上一轮难度优先、按天衰减、模式初始难度与规则默认回退、难度夹取、平台参考速度覆盖且不回写共享规则）、`UserServiceImplTest` 18 用例（资料部分字段更新与空用户名保护、头像类型/大小/用户存在性校验与入库、统计空列归零、日统计五种查询形态、按场次加权的周期汇总）、`LabCatalogServiceTest` 20 用例（种子幂等、系统/用户预设隔离与归属校验、参数区间与不可序列化拒绝、算法局部更新、存量坏 JSON 报错）、`LoginServiceImplTest` 18 用例（用户名边界、密码错误计数与禁用/不存在分支、MFA 两步状态机与挑战令牌吊销、成功登录刷新最后登录时间）、`InternalDictionaryServiceImplTest` 11 用例（词库归属过滤、系统/自定义取词分流与分页上限、练习统计合并/负数归零/熟练度与难度分档）。测试暴露并修复两个真实缺陷：① `UserServiceImpl.getDailyStats` 单日查询无记录时用 `List.of(null)` 组装结果，抛 NPE 而非返回空列表，改为 `Optional.map(List::of).orElseGet(List::of)`；② `deploy/check-coverage.ps1` 因文件头存在**双 BOM**，PowerShell 5.1 无法解析 `param` 块，`$MinimumLine` 实际为 `$null` 导致门禁恒通过，已去除重复 BOM 并复验 `-MinimumLine 0.99` 以非零码失败。后端全量 `mvn -o test` 117 套件 / 695 用例 0 失败，总行覆盖率 55.7% → 60.58%（5957/9833），门禁阈值 50% → 55%，CI 同步。

**后端核心服务与 IM 长连接补测（2026-12-12，第二轮）**：`StatsServiceImplTest` 扩充至 21 用例（行为分析聚合与空数据、训练建议与兜底文案、按日/周/年聚合趋势与空时间跳过、时间范围别名归一、跨周错误对比四种变化率边界，原周期对比与专项包用例保留），未覆盖行由 89 降至 5（行覆盖 98.0%）；新增 `OvernightImWebSocketHandlerTest` 15 用例（握手注册与好友在线广播、匿名/禁用拒绝、30 秒状态缓存、PING/PONG、ACK 忽略、限流拒绝、TYPING 广播、单聊/群聊 @ 提及与 ACK 字段、业务异常回错、坏帧静默、传输错误与关闭的在线态维护、空闲清理与缓存淘汰），行覆盖 95.3%。同批新增 `CharacterStatsServiceImplTest`（字符统计累加/类型推断/limit 下限，行覆盖 98.2%）、`UserBootstrapServiceImplTest`（空用户跳过、系统模式与怪物复制、缺省值、已配置不重复写入，100%）、`UserConfigServiceImplTest`（默认配置、局部更新校验、音效组合开关，100%）、`TokenServiceImplTest`（刷新三重校验、禁用/缺失用户、改密与 MFA 受限标记、登出吊销，100%）与 `ConfigAdminServiceTest`（分页元数据与 pageSize 上限、配置更新字段校验、局部更新空值保护、怪物占比 JSON 序列化失败、自适应日志按日均值/峰值，100%）。后端全量 `mvn -o test` 122 套件 / 757 用例 0 失败，总行覆盖率 60.58% → 66.4%（6534/9833），门禁阈值 55% → 60%（脚本默认值与 CI 同步）。

**共享库安全与跨服务客户端补测（2026-12-12，第三轮）**：`libs/kernel` 新增 5 个公共组件测试类（`GlobalExceptionHandlerTest` 9 用例、`AdminFilterTest` 4、`AdminPageSupportTest` 5、`TraceIdFilterTest` 3、`BusinessExceptionTest` 3），并扩充 `LocalFileStorageTest` 覆盖 IO 异常包装与非空目录删除降级，kernel 行覆盖 70.1%；`libs/security` 首次建立单测（`JwtTokenProviderTest` 9、`JwtAuthenticationFilterTest` 11、`TokenRevocationServiceTest` 10、`SecurityChainFactoryTest` 1），覆盖角色白名单降级、改密/MFA 受限端点、吊销 TTL 与 Redis 降级，行覆盖 87.2%；`libs/remote` 首次建立单测（`UserProfileRemoteClientTest` 10、`NotificationRemoteClientTest` 3、`UserAuditRemoteClientTest` 2），覆盖 URL 归一化、读接口 fail-open、身份/建用户 fail-closed 与旁路写失败降级，行覆盖 93.8%。`user-svc` 将 `FriendServiceImplTest` 扩充至 17 用例（申请重提与状态冲突、接受/拒绝、删除、拉黑/解除、黑名单与在线态降级）、新增 `UserRegistrationInitServiceImplTest` 3 用例、`InternalAdminServiceImplTest` 扩充 7 用例，`FriendServiceImpl` 行覆盖 98.8%，user-svc 行覆盖 72.8%。后端全量 `mvn -o test` 136 套件 / 859 用例 0 失败，总行覆盖率 66.4% → 70.0%（7124/10181），门禁阈值 60% → 65%（脚本默认值与 CI 同步）。

**chat/auth/dict 与 game-core 补测（2026-12-12，第四轮）**：`chat-svc` 新增会话查询、发送消息、撤回消息、DTO 映射、会话支持与 IM 传输层等 12 个测试类（含群消息每成员一行、未读/@ 广播、clientMsgId 幂等、seq 冲突重试、附件 ACL），并扩充附件服务、消息门面与内部管理测试，行覆盖 60.9% → 89.7%；`auth-svc` 新增 MFA 加密/策略、注册、注销远程清理、票据与登录控制器测试，行覆盖 → 87.1%；`dict-svc` 新增词典视图映射、公开/管理控制器与账号数据删除测试，行覆盖 11.3% → 86.3%；`game-core-svc` 新增字符类型配置、词库内部客户端、出站视图映射与赛前推荐测试，行覆盖 72.6% → 77.4%，并修复 `RecommendationServiceImpl` 在统计服务返回空建议时直接解引用 `summary` 的潜在 NPE（改为缺失摘要降级）。后端全量 `mvn -o test` 171 套件 / 1051 用例 0 失败，总行覆盖率 70.0% → 80.5%（8198/10182），门禁阈值 65% → 70%（脚本默认值与 CI 同步）。

**内核契约与用户/AI 出入口补测（2026-12-12，第五轮）**：`libs/kernel` 新增 `EnumContractTest`（游戏模式前后端映射、好友关系状态按编码/描述解析、通知类型未知值降级、已读判定、配置层级顺序、审计动作契约）、`ResultMessageTest`（成功/错误四种工厂）与 `LeaderboardDTOTest`（榜单投影构造函数字段位），行覆盖 70.1% → 98.0%；`user-svc` 新增 `UserViewMapperTest` 与 7 个控制器测试（用户档案/搜索/头像归属、好友申请与拉黑、设置与训练目标未登录显式失败、内部用户 404 语义与结算回写、内部好友判定、内部管理角色更新失败 400），行覆盖 72.8% → 89.4%；`ai-svc` 新增 `LlmWorkflowClientTest`（配置校验、Bearer 头、五种响应形态解析、超长截断、非 2xx/空体/超时/未知异常包装）、`GameCoreClientTest`（读接口降级为空、ISO 区间参数）、`CozeWorkflowProviderTest`（用量未知标记）、`AccountDataDeletionServiceTest`（先消息后会话、空用户幂等）与 `AiControllerTest`（配额/摘要/对话/会话分页与删除归属），行覆盖 72.9% → 89.0%。后端全量 `mvn -o test` 187 套件 / 1124 用例 0 失败，总行覆盖率 80.5% → 84.1%（8563/10182），门禁阈值 70% → 75%（脚本默认值与 CI 同步）。

**网关/实验/后台入口补测（2026-12-12，第六轮）**：`api-gateway` 新增 `HttpApiKeyValidatorTest`（远程校验信封解析、缺失 data/无效 valid、scopes 为空、5xx 上抛、超时上抛，锁定 fail-closed）、`WindowLimiterGuardTest`（构造参数校验、内存限流委托、摘要稳定性与不落明文）与 `OpenApiClientConfigTest`，并补齐 `GatewayGuardFilterTest`（缺失远端地址、非法 traceId 重生成、非 Bearer 跳过用户限流、执行顺序），行覆盖 80.2% → 95.3%；`lab-svc` 新增 `LabControllerTest`、`LabAdminControllerTest` 与 `LabRunServiceValidationTest`（必填/状态/时长校验、metrics 体积上限与降采样、时间窗解析与非法格式、更新仅覆盖显式字段、预设派生命名、脏 JSON 与 404），行覆盖 76.0% → 92.3%；`admin-svc` 新增 `AdminLocalControllerTest`（概览按段容错、令牌透传）、`WorkbenchAppsControllerTest`（authorities 决定可见性）、`InternalAccountAuditControllerTest`、`AccountDataDeletionServiceTest`、`RetentionCleanupJobTest` 并扩充操作日志分页过滤测试，行覆盖 82.1% → 94.2%。后端全量 `mvn -o test` 198 套件 / 1166 用例 0 失败，总行覆盖率 84.1% → 85.6%（8714/10182），门禁阈值 75% → 80%（脚本默认值与 CI 同步）。

**game-core 控制器/规则/模型入口补测（2026-12-12，第七轮）**：`game-core-svc` 新增 12 个测试类——`GameRuleAdminControllerTest`（规则生效视图、草稿 payload 解包/整包、发布与回滚、版本列表、灰度白名单混合数字与逗号串解析、百分比缺省、仿真三形态与非法候选权重拦截）、`StatsControllerTest`（12 个统计查询本人校验与参数透传、越权/空 userId 403）、`GameRecordControllerTest`（上传取登录身份、查询默认本人、跨用户 403、单局/最佳空值）、`PersonalDataExportControllerTest`（附件头、审计事件不含内容、匿名/非数字身份拒绝）、`InternalPlayerDataServiceImplTest`（匿名降级、limit 缺省 20/上限 100、字符摘要映射）、`DictionaryWordSourceStrategyTest`（自定义+启用系统词库合并、空白/超长/空词过滤、词池为空回落自适应）、`GameRecordQueryServiceImplTest`（分页默认值、单局 404、同水平聚合空行容错与一位小数归一）、`GameConfigInternalAdminControllerTest`（查询透传、更新缺失 400、遗留规则按 URI 取键）、`CharacterStatsControllerTest`（批量更新归属、实体转 View、弱项 limit）、`RecordInternalAdminControllerTest`（查询/修补/级联删除）、`LeaderboardControllerTest`（总榜/周期/搜索/他人详情、我的排名取登录态）、`ModelInternalAdminControllerTest`（模型常量/初始化参数/自适应日志/用户参数与更新失败语义），并重写 `UserModelServiceImplTest` 为 9 用例（补系统参数初始化映射、空参数跳过、回读失败显式异常）与新增 `RecordAdminServiceTest` 8 用例（分页收敛、修补保护主键/归属、级联清理、计数）。game-core 行覆盖 77.4% → 88.1%。后端全量 `mvn -o test` 211 套件 / 1254 用例 0 失败，总行覆盖率 85.6% → 89.3%（9088/10182），门禁阈值 80% → 85%（脚本默认值与 CI 同步）。

**前端逻辑层单元测试补强（2026-12-11）**：针对 §10 指出的前端零覆盖纯逻辑文件，新增 8 个 Vitest 测试文件（29 用例）：`features/im/mentions`（@提及全名边界、正则转义、去重、候选过滤）、`features/im/messageMerge`（clientMsgId/id 合并、时间排序、撤回窗口、预览文案）、`features/aichat/format`（今日/今年/跨年时间、失败与推荐文案）、`workbench/activity`（启用过滤、失败降级、倒序截断）、`workbench/search`（注册覆盖/注销、失败降级）、`workbench/appPaths`、`features/game/prepare/modes`、`utils/index`（错误识别、查询串、格式化）；同时修正 `Params` 类型误用 `keyof URLSearchParams` 导致业务查询键无法传参的问题。验证：`pnpm test` 35 文件 / 180 用例通过，`pnpm run test:coverage` 逻辑层行/语句 24.89%、函数 53.28%（阈值 20%/45%），`pnpm run build` 通过。

**下一步（阶段 D）**：T9 的 MFA 与细分角色项已完成（TOTP + 一次性恢复码 + 角色强制 + 密钥外置；权限点模型 + 客服/内容审核只读角色，见上段），安全维度剩余「权限点编辑/授权审计界面」，待运营需要动态调整权限时再建，不在代码里预置界面；验收回归已固化为流程：发布清单要求按 `acceptance-cases.md` 抽测，并把用例 ID、结果与证据写入 `deploy-and-release.md` §8 发布记录，不再单列为待办。在 staging 执行容量压测与 `005` 重算并留下基线记录；外部 AI 审核完成生产凭据联调（HTTP 适配已落地，默认关闭、失败默认拒绝）；账号注销与数据保留自动清理已完成（清理任务默认关闭，需按运营手册 §6.7 先在 staging dry-run 验证）。恢复演练已在本地临时实例完成数据层与服务层闭环（备份恢复 + 8 服务由恢复库启动 + 冒烟与写链路通过），仍待在 staging 用目标环境备份复演并留档后按季度归档；分布式追踪已接入可选 Zipkin（Brave 桥接 + Zipkin 上报，默认关闭；若需长期留存 span，可在 staging 按需替换为 Tempo/Jaeger 后端）（开放 API 按密钥限流与每日配额已完成）。首次登录强制改密已完成（默认口令账号的令牌只放行改密/登出/me/刷新，其余 403；改密后重新登录）。阶段 C 全部完成：T18–T20、T22–T24、登录失败锁定、traceId 全链路、跨周期对比、AI/排行窗口口径文案、成就分享、专项训练包、AI 每日配额、AI 内容安全兜底、开放读 API 与 API Key 均已落地；可观测栈（Prometheus 告警 + Loki/Promtail 集中日志 + Grafana 总览看板 + 日志调级端点）已完成；开放 API 调用量统计（今日/近 7 天 + 按日明细）已完成。

**外部环境验证清单（当前本机不可执行，需目标环境）**：

1. **容量基线**：需可安装 k6 的 Linux 主机、staging 网关地址与压测账号；执行 `typingGame/deploy/loadtest/read-path.js` 与 `settle-path.js`，记录 P95、错误率、网关 429 与资源水位，结果留档但按约定不入库。本机无 k6 时可用 `deploy/loadtest/local/LocalReadLoadTest.java` 取只读参考值（见下文「本地只读容量参考」），但同机压测不能替代目标环境性能结论。
2. **`005` 重算**：在 staging 先备份并记录基线，再执行 `typingGame/deploy/migrations/005-recompute-user-summary.sql`，执行前后各跑一次脚本内一致性查询（应为 0 行），留档时间与结果；禁止在未备份的生产库直接执行。
3. **数据保留清理**：先在 staging 设 `RETENTION_CLEANUP_ENABLED=true`、`RETENTION_CLEANUP_DRY_RUN=true` 运行一个调度周期，核对四服务日志中的候选计数与截止时间，再切正式删除并抽验；默认关闭状态保持不变。
4. **staging 恢复演练**：使用目标环境备份在隔离实例复演「备份 → 删除 → 恢复 → 启动服务 → 冒烟 → 校验和」，按季度归档；本机数据层与服务层演练已通过，但不替代目标环境。
5. **AI 审核生产凭据**：配置 `AI_MODERATION_URL`（及供应商所需凭据）后验证放行、拒绝、超时三类响应；无凭据时保持默认关闭，内容安全仅靠本地关键词兜底。
6. **GitHub 推送**：443 超时属网络出口问题，改用 SSH（22/443）或代理后推送 `github master`；与代码质量无关。

**本地只读容量参考（2026-12-11，本机）**：本机无 k6，新增 JDK 22 单文件工具 `typingGame/deploy/loadtest/local/LocalReadLoadTest.java`（接口组合对齐 `read-path.js`：登录 → 排行榜 → 系统词库 → 游戏配置 → 用户配置；虚拟线程施压，输出每接口计数、错误、429 与 P50/P95/P99）。以本机 MySQL 8.0.30 + Redis + Nacos 启动 gateway/auth/user/game-core/dict 五服务，临时将网关限流抬至 `GATEWAY_IP_PER_SECOND=100000`、`GATEWAY_USER_PER_SECOND=100000`，用专用账号 `loadtest_local`（本次注册）压测：10 并发 30s（9,376 请求，RPS 312.5，0 错误、0 个 429，P95 7–11ms）；50 并发 30s（42,908 请求，RPS 1,430.3，0 错误、0 个 429，P95 10–14ms）；100 并发 30s（69,464 请求，RPS 2,315.5，0 错误、0 个 429，P95 20–38ms）。结论：本机单实例只读链路在 100 并发内未触线；但压测端与服务同机、数据量小、未覆盖写链路与外部依赖，**不能替代 staging/prod 容量基线**，正式结论仍按上条第 1 项采集。

**本地结算写链路参考与并发缺陷修复（2026-12-11，本机）**：新增 `typingGame/deploy/loadtest/local/LocalSettleLoadTest.java`（请求体与 `settle-path.js` 对齐，默认只自检不写入，需显式 `--write`）。首轮 5 并发 30s 即复现真实缺陷：205 次提交中 4 次 500，日志为 `Duplicate entry '<userId>-ENDLESS_ADAPT' for key 'user_model_params.uk_user_model_params_user_mode'`——新账号首次结算并发初始化自适应参数时，`merge` 在 MySQL 默认 REPEATABLE READ 快照下读不到其他请求已提交的行，被判为新增而重复 INSERT 撞唯一键。修复：新增独立 Bean `UserModelParamsCreator` 用 `REQUIRES_NEW` 执行插入并在唯一键冲突后回读胜出行（避免快照读不到）；`UserModelServiceImpl.findOrCreateUserModelParams` 统一「先查 → 插入 → 冲突回读」，登录初始化与结算共用；`GameRecordServiceImpl.saveRecord` 显式 `@Transactional(isolation = READ_COMMITTED)`，使兜底后的回读与后续 `merge` 能看到并发提交。复测（专用账号，10 并发 30s、迭代间隔 300ms）：730 次提交全部 200，0 失败/0 429/0 超时，P50 16ms、P95 485ms、P99 2.7s、RPS 24.3；复查该账号对局 730 行、模型参数仅 1 行。新增 `UserModelServiceImplTest` 3 条用例覆盖「已存在」「首次插入」「冲突回读」。写链路会在目标环境产生真实数据，清理规则见 `typingGame/deploy/loadtest/README.md` §4；本机结果同样不替代 staging 正式基线。

**覆盖率门禁（2026-12-11）**：后端 `typingGame/pom.xml` 引入 JaCoCo 0.8.12（`prepare-agent` 注入探针，`test` 阶段生成 HTML/XML/CSV），新增 `typingGame/deploy/check-coverage.ps1` 汇总各模块 `target/site/jacoco/jacoco.xml` 行覆盖率并按阈值阻断；CI `backend` job 在 `mvn -B test` 后执行 `pwsh -File deploy/check-coverage.ps1 -MinimumLine 0.43`（该阶段为首次接入阈值；2026-12-11 后端核心域补测后上调至 0.50，2026-12-12 服务层补测后再上调至 0.55、后端核心服务与 IM 长连接补测后上调至 0.57、统计/初始化/配置/令牌服务补测后上调至 0.60、共享库与 user-svc 补测后上调至 0.65、chat/auth/dict 与 game-core 补测后上调至 0.70、内核契约与用户/AI 出入口补测后上调至 0.75、网关/实验/后台入口补测后上调至 0.80、game-core 控制器/规则/模型入口补测后上调至 0.85、第十六轮规则/会话/群聊补测后上调至 0.87、第十七轮安全防线/AI 降级补测后维持 0.87、第十八轮实验室/词库/网关补测后维持 0.87，见下方补测与收尾记录；脚本 2026-12-12 修正了双 BOM 导致 `param` 块失效的问题，第十六轮该问题再次出现并复修）。首次接入实测总行覆盖率 45.5%（4249/9337），各模块：game-core 40.4%、chat 52.3%、user 38.8%、ai 71.4%、auth 43.5%、dict 11.3%、lab 46.2%、admin 56.1%、libs 28.6%、gateway 80.2%、civ 82.8%；当时 `-MinimumLine 0.5` 已验证会以非零码失败。前端 `app-64/vitest.config.ts` 启用 `@vitest/coverage-v8`，统计逻辑层（features/workbench/game/db/services/utils/hooks/contexts/lib，排除 pages/components/ui/types 与远程应用装配），阈值行/语句 ≥ 20%、函数 ≥ 45%，新增 `pnpm run test:coverage` 并在 CI 取代纯 `pnpm test`；首测逻辑层行覆盖 21.71%、函数 50%，`--coverage.thresholds.lines=99` 已验证会失败。阈值均作为渐进基线只允许上调，`dict-svc` 与前端逻辑层为零覆盖的大文件（`services/*`、`game/GameEngine` 等）列为后续补测试优先项。

**保留清理本地前置演练（2026-12-11，本机）**：复用本机 MySQL 8.0.30（3306）、Redis（6379）与 Nacos（8848），按 `local` profile 分别以 `RETENTION_CLEANUP_ENABLED=true`、`RETENTION_CLEANUP_DRY_RUN=true`、`RETENTION_CLEANUP_CRON=0 */1 * * * *` 启动 ai/chat/admin/game-core 四服务，各调度一次并输出「试运行(未删除)」统计：ai `消息=0, 会话=0`、chat `消息=0, 附件=0, 通知=0`、admin `日志=0`、game-core `遗传关系=0, 怪物尝试=0, 轮次=0, 会话=0, 对局明细=0, 模型日志=0`，说明 cron 覆写与四服务调度均生效。为验证非零路径，向 `typing_game_ai` 写入 200 天前的合成会话与消息（标题 `dryrun-evidence-20261211`、内容 `dryrun-evidence-message`），ai-svc 下一周期输出「消息=1, 会话=1」，复查两表各仍有 1 行，证明 dry-run 只统计不删除；演练后已停止四服务，并经用户授权按精确标识清理该合成数据（复查均为 0）。结论：dry-run 语义与四服务调度已在本机验证；staging 上「跑一个调度周期 → 核对日志 → 切正式删除并抽验」仍按上条第 3 项执行，本地结果不替代目标环境验证。

**词库/鉴权内部入口与 MFA 补测（2026-12-12，第八轮）**：`dict-svc` 新增 `InternalAdminControllerTest`（词库分页/关键字/可见性过滤透传、词条分页、概览计数）、`OpenDictionaryControllerTest`（系统词库公开视图映射与空目录）、`InternalDictionaryControllerTest`（SYSTEM/CUSTOM 来源大小写路由、用户词库归属校验、请求词去重保持顺序、空过滤保持 null、练习回写 updated 结构），扩充 `InternalAdminServiceImplTest`（分页收敛 page≥1/size≤200、系统/用户词库按 dictId 倒序、词条默认分页、概览计数）；`auth-svc` 新增 `InternalAdminApiKeyControllerTest`（分页出站、密文仅创建返回、吊销幂等、按日用量）、`InternalApiKeyControllerTest`（空请求按无效且不触达服务、有效请求透传），扩充 `MfaServiceImplTest` 13 用例（凭证缺失 404、绑定写入密文且保持 disabled、用户资料不可用时以 user-{id} 生成绑定账号、已启用 409、密钥缺失 400、密文不可解 500、未启用校验 false、恢复码过短拒绝、禁用前置密码校验、禁用验证码错误保持启用、资料不可用降级仍可禁用）。dict-svc 行覆盖 86.3% → 94.3%，auth-svc 87.1% → 91.6%。后端全量 `mvn -o test` 216 套件 / 1288 用例 0 失败，总行覆盖率 89.3% → 90.0%（9166/10182），85% 阈值保持不变（缓冲 5.0 点）。

**前端 hooks/contexts 与核心组件渲染级补测（2026-12-12，第九轮）**：前端测试环境补齐 DOM 能力（`jsdom` 26 + `@testing-library/react`/`dom`，仅 devDependencies，兼容 CI Node 20），对原先零覆盖的 React 编排层与核心展示组件新增 16 个测试文件、105 用例：`features/im/useChatSession`（单聊/群聊初始化、推送 MESSAGE/ACK/READ/RECALL/TYPING/ERROR 合并、HTTP 与 WS 发送、表情/图片/语音附件、撤回、搜索定位懒解析会话行、群信息刷新）、`features/game/hooks/useGameSession`（会话与首轮加载、默认参数降级、引擎创建与销毁、暂停/恢复/音效开关/重开、结算上传与失败提示、轮次结算与下一轮调参、输入与怪物事件、键盘转发）、`contexts/AuthContext`（本地 token 恢复、401 清理、登录/MFA 挑战/二次验证/注册/登出、会话失效广播跳转、Provider 外使用报错）、`features/admin/useAdminQuery`（自动/提交式取数、筛选回第一页、过期响应丢弃、错误回调、StrictMode 去重）、`features/aichat/useAiChatSessions` 与 `useConversationMessages`（历史倒序归一、乐观气泡替换、失败占位、新会话回调、删除回退）、`features/game/prepare/useCharTypePreference`（按模式加载、空选择拦截、保存成功/失败）与 `usePrepareDictionaries`（系统词库失败降级）、`features/game/hooks/useRoundComparison`、`useFullscreen`（标准/前缀全屏 API 与错误分支）、`features/im/useVoiceRecorder`（授权失败、计时、完成/取消、60 秒自动停止）、`hooks/use-im-socket`（引用计数、最新闭包、卸载释放）与 `hooks/use-mobile`（768px 断点）；组件层覆盖 `features/game/components/GameResultView`（概要/详细视图、排行与对比空态、按钮回调）、`features/im/ChatMessageList`（收发气泡、群成员名兜底、引用/撤回/已读、附件与搜索高亮）、`features/aichat/SessionList`（加载/错误/空/列表四态、置顶与选中、删除禁用）。前端 `pnpm test` 63 文件 / 530 用例 → 79 文件 / 635 用例，`pnpm run test:coverage` 逻辑层行/语句 61.55% → 80.42%、函数 92.58% → 95.67%，阈值由 60%/90% 上调至 75%/90%（保留 5.42 点行覆盖缓冲）。

**前端 IM 群管理与写信栏渲染级补测（2026-12-12，第十轮）**：新增 3 个组件测试文件、30 用例——`features/im/GroupDialogs`（建群名称校验与好友多选、好友加载失败/空态、创建失败提示、群主与成员视角差异、公告保存、禁言/移出、邀请过滤已在群好友、退出/解散确认与失败提示）、`features/im/ChatComposer`（输入联动 typing、Enter 发送与 Shift+Enter 换行、禁言只读与空输入禁用、发送中 spinner 与按钮禁用、贴纸面板开合、附件选择回调、群聊 @候选过滤与昵称补全、引用块取消、录音条取消/停止与错误文案）、`features/im/StickerPanel`（内置表情发送、关闭、我的表情包加载/空态/失败降级、缩略图发送附件 id、上传后重新加载、移除后列表剔除）。前端 `pnpm test` 79 文件 / 635 用例 → 82 文件 / 665 用例，`pnpm run test:coverage` 逻辑层行/语句 80.42% → 87.04%、函数 95.67% → 95.19%（新纳入文件拉低函数均值但行覆盖提升）、分支 89.6%，阈值由 75%/90% 上调至 80%/90%（保留约 7 点行覆盖缓冲）。

**前端 IM 会话外壳与 AI 聊天装配补测（2026-12-12，第十一轮）**：新增 7 个组件测试文件、52 用例——`features/im/ChatThread`（加载/未找到/单聊/群聊四态、连接状态条与消息计数、输入中提示、禁言只读、文件保存成功/失败与附件名回退、转发与群管理对话框接线、`?msg=` 锚点定位成功/失败与 3 秒高亮取消、URL 参数清理）、`features/im/ForwardDialog`（关闭不加载、好友/群聊列表与数量、好友与群转发目标、失败文案与通用兜底、列表加载失败、空态、草稿消息禁用）、`features/im/SearchDialog`（空关键词禁用、结果渲染与收发方名称兜底、无结果/失败提示、群聊与单聊跳转锚点、未登录只跳转不导航）、`features/im/mediaBubbles`（语音附件未就绪禁用、时长四舍五入、播放/暂停图标切换与事件复位、播放被拒绝回退、表情包加载态与图片渲染）、`features/aichat/ChatPanel`（加载/错误/推荐问题三态、双角色气泡与思考/失败态、发送去空格与清空、Enter/Shift+Enter、发送中禁用与错误、窄屏返回与清空会话显隐）、`features/aichat/AiChatApp` 与 `CoachChat`（列表/聊天双栏切换、新建/选择/删除会话与删除失败告警、列表重试与消息重试、单会话新 id 接管与清空回到未落库态）。`pnpm run test:coverage` 逻辑层行/语句 87.04% → 94.22%、函数 95.19% → 96.13%、分支 90.16%，阈值由 80%/90% 上调至 88%/90%（保留约 6 点行覆盖缓冲）。

**前端工作台平台件与账号/配置外壳补测（2026-12-12，第十二轮）**：新增 6 个测试文件、35 用例——`workbench/RemoteAppHost`（无 remote 空渲染、iframe 沙箱/入口 hash/标题与兜底高度、合法 HELLO 签票换票后下发 CONTEXT、非白名单来源与协议版本丢弃、签发失败提示与告警、登录失效下发 LOGOUT、宿主路由变化透传 ROUTE 并更新 hash、应用内 ROUTE 同步 `history.replaceState`、RESIZE 高度自适应、非法 ROUTE/RESIZE 与外部来源忽略）、`workbench/LegacyRedirect`（参数替换与 URI 编码、query/hash 保留）、`contexts/GameConfigContext`（默认配置、本地合并、旧模式迁移与未知模式回退、损坏缓存回退、更新/重置持久化、Provider 外调用报错）、`features/settings/SoundPreferenceSync`（未登录不请求、布尔值同步、非布尔与失败静默、卸载丢弃迟到响应）、`features/im/attachmentBlob`（对象 URL 生成/卸载释放、失败回退、附件切换重载、下载临时链接与文件名兜底）、`features/social/AddFriendDialog`（空白关键词拦截、搜索加载/命中/空态/失败、UID 兜底、附加消息计数与提交、重复申请与失败提示、关闭重置）。前端 94 个测试文件 / 749 用例，`pnpm run test:coverage` 逻辑层行/语句 97.52%、函数 97.01%、分支 90.48%，阈值由 88%/90% 上调至 92%/92%（保留约 5 点行覆盖缓冲）。

**前端工作台事件总线/生命周期/远程注册与首页契约补测（2026-12-12，第十三轮）**：新增 4 个测试文件、22 用例，并向既有 `workbench/registry` 护栏补 6 例，合并 `useToast` hook 级用例到既有文件——`workbench/bus`（精确应用投递、多订阅与退订幂等、单订阅异常隔离不影响其他订阅且记录 `app::boom`、无订阅静默、`useWbEvent` 卸载退订）、`workbench/useAppLifecycle`（无生命周期空清理、cleanup 先于 onDeactivate、activate 抛错仍执行停用、清理异常只记录、hook 激活与卸载、缺少应用时零行为、同 appId 不重复激活且 appId/登录态变化重激活）、`workbench/registry.remote`（未登录清空且不请求、合法条目转换并校正 homePath/分类/权限、桥接路由注入幂等、非法 id/basePath/沙箱/来源丢弃、拉取失败降级为空、订阅广播与退订）、`features/home/content`（机制 01-03、模式 A/B、四类怪物分值与主题色、按键说明）；`workbench/registry` 补运行时注册护栏（合法条目并入合并视图与路径解析、按 order 升序、空 Origin 白名单/未知 category/未知 permission 整条拒绝、id/basePath 前缀嵌套（含大小写）/order 冲突拒绝、整表替换后旧条目不可解析），`registry.ts` 行覆盖 40% → 100%；`game/MonsterGenerator` 补进化历史超 100 条裁剪、易错字符前 10 过滤与变异子集、未知类型速度回退，行覆盖 91.19% → 97.92%、函数 94.44% → 100%；`hooks/use-toast` 补充订阅新弹窗、`onOpenChange(false)` 关闭、4 秒延迟移除、批量 `dismiss()` 与去重窗口过期后可再次弹出，并删除重复的 `use-toast.test.tsx`（用例合并到 `.test.ts`）。前端 95 个测试文件 / 764 用例，`pnpm run test:coverage` 逻辑层行/语句 98.71%、函数 97.96%、分支 90.75%，阈值由 92%/92% 上调至 93%/93%/92%（保留约 5.7 点行覆盖缓冲）。

**文明树服务入口补测（2026-12-12，第十四轮）**：`civ-svc` 新增 `CivControllerTest`（公开快照透传：200 + success 包装 + 服务返回值原样）与 `CivSeedRunnerTest`（启动仅委托 `ensureSeed`，幂等由服务层负责），补上此前零覆盖的对外入口与启动种子编排；civ-svc 行覆盖 82.6% → 88.7%，后端总行覆盖率 90.0% → 90.1%（9175/10182），85% 阈值不变。

**AI 保留清理/内部账号与用户头像存储补测（2026-12-12，第十五轮）**：`ai-svc` 新增 `RetentionCleanupJobTest`（调度委托 + 清理异常吞掉不中断定时线程）、`InternalAccountControllerTest`（注销编排依赖的幂等删除结果与 success 包装），行覆盖 89.0% → 90.8%；`user-svc` 新增 `AvatarFileStoreTest`（保存后定位/内容一致、读取流异常转统一 IllegalStateException、空输入拒绝），行覆盖 89.4% → 90.1%；后端 221 个测试套件 / 1296 用例全部通过，总行覆盖率 90.1% → 90.3%（9195/10182），85% 阈值不变。

**game-core 规则/会话/轮次与 chat-svc 群聊/已读补测（2026-12-12，第十六轮）**：`game-core-svc` 新增 `DifficultyEngineTest`（缺失观测与死区、难度步长上下限、冷启动小样本缩放、准确率/速度投影、时间衰减下限、怪物占比溢出重分配、暴露权重各分支、加权抽取与仿真序列回退）、`RuleValidatorTest`（默认规则、null 与 37 个字段越界分支、遗传规则 8 个非法组合）、`GameSessionServiceImplTest`（建局字段填充与客户端模式映射、空请求回退默认模式）、`GameConfigControllerTest`（生效配置/字符类型读写/推荐与下一轮参数透传/建局取登录身份）、`DictionaryPracticeClientTest`（空入参短路、updated 解析、非数字与异常回退 0）；扩充 `RuleConfigServiceTest` 至 24 用例（草稿字段合并与版本递增、坏 payload/未知键、灰度白名单去重与上限、灰度坏载荷跳过、缓存失效后视图区分默认与生效）、`GameRoundServiceImplTest` 至 11 用例（会话/轮次/版本/状态校验、统计不一致与非法结果、无 key 怪兽与空错误数兜底、遗传父本关系落库与缺失父本、重复上报耗尽计划、损坏计划、重复结算零尝试）。`game-core` 行覆盖 88.1% → 93.2%。`chat-svc` 扩充 `GroupServiceTest`（名称空值、成员过滤、邀请空名单与 50 人上限、移出自己/空目标、非群主解散、公告空值、我的群聊过滤缺失群、成员资料缺失兜底、入群校验与空花名册跳过广播）、`MessageReadServiceTest`（缺失/已读消息、全部会话已读、未知会话跳过、未读数推送、好友已读未知会话、删除消息归属四种分支）、`ImNotifierTest`（撤回目标去重过滤、未读数推送），`GroupService`/`MessageReadService`/`ImNotifier` 行覆盖分别升至 100%/100%/100%，`chat-svc` 行覆盖 89.7% → 94.0%。`libs/security` 补 `SecurityChainFactoryTest`（声明式规则顺序、OPTIONS 放行、CORS/匿名开关、JWT 过滤器装配）、`JwtTokenProvider` 便捷重载、`TokenRevocationService` Redis 异常吞掉、`JwtAuthenticationFilter` MFA 阶段 OPTIONS/空路径分支，安全库行覆盖 87.2% → 100%。`user-svc` 补 `GameCoreBootstrapClient`（null 短路、基址尾斜杠归一、下游失败不阻断）、`InternalUserServiceImpl`（空批量/全 null 过滤、全量 ID、新用户汇总、日统计空值与默认日期、重复用户名与唯一约束竞态 409、创建后初始化、删除空 ID、用户名空值与登录时间触达），`TrainingGoalServiceImpl` 补空参数、同目标不归档与空目标进度；`InternalUserServiceImpl`/`GameCoreBootstrapClient` 行覆盖均达 100%，`user-svc` 行覆盖 90.1% → 95.1%；`civ-svc` 补种子写入缺失前置/空 JSON 字段，行覆盖维持 88.6%（剩余为启动类、安全/缓存配置与防御分支）。前端扩充 `features/im/useChatSession`（群聊推送/未读清标、WS 群聊发送、断线不发送、表情/语音失败、懒解析会话行、typing 自动结束、按 clientMsgId 撤回）至 32 用例，文件行覆盖 90.16% → 99.45%；`features/civ/layout` 补未知时代/领域兜底、跨域父依赖与同域兄弟链，行覆盖 93.18% → 100%；`utils/index` 补未传查询串与日期格式覆盖。修复 `deploy/check-coverage.ps1` **再次出现的双 BOM**（`param` 块失效导致 `-MinimumLine` 不生效），去除重复 BOM 后以 `-MinimumLine 0.99` 验证失败路径（退出码 1），并将默认阈值上调至 87%、CI 同步 `-MinimumLine 0.87`。

**安全防线、AI 降级与文明树服务补测（2026-12-12，第十七轮）**：`civ-svc` 新增 `CivTreeServiceTest`（时代/领域/节点快照映射、脏 `materials`/`prerequisites` JSON 单字段降级、已有数据跳过种子、版本空白归一为 `unversioned`、并发版本冲突吞掉、种子读取失败显式报错），扩充 `CivSeedWriterTest`（JSON 序列化失败转 `IllegalStateException`），civ-svc 行覆盖 88.6% → 91.4%（剩余为启动类、安全/缓存配置与不可达防御分支）；`auth-svc` 扩充 `LoginAttemptGuardTest`（计数缺失放行、空用户名归一 key、increment/delete 异常吞掉、TTL 缺失或读取失败回退 15 分钟、脏计数按 0 处理）、`TotpServiceTest`（非法 base32 与空密钥失败、epoch 边界负步长跳过、签发者/账号空白默认值），auth-svc 行覆盖 91.6% → 93.4%；`ai-svc` 扩充 `AiQuotaGuardTest`（配额关闭不触达 Redis、用量写入失败放行、快照读取失败降级、缺值按 0、限额 0 时剩余 -1）、`OpenAiCompatibleProviderTest`（未配置端点、网络/未知异常包装、空 choices、负 token 视为未知、超长回复截断 12000）、`AiServiceImplTest`（空指标、错误数下降、空对比列表）、`AiChatServiceImplTest`（复用自有会话、越权会话拒绝、默认系统提示、脱敏与用量埋点异常不影响回复），ai-svc 行覆盖 90.8% → 94.0%。

**实验室运行、词库解析与网关鉴权补测（2026-12-12，第十八轮）**：`lab-svc` 扩充 `LabRunServiceTest`（缺失运行更新/删除拒绝、按算法过滤与分页夹取、基于标题/兜底名称派生预设、长备注截断、presetId 与时间解析、schema 版本过期标记、JSON 序列化失败包装）与 `ParamLimitsTest`（非整数、非数字、越界、空参数），行覆盖 92.3% → 94.5%；`dict-svc` 扩充 `DictionaryAdminServiceImplTest`（描述清空、非布尔启用标记兜底、无名称导入回退文件名、缺 dictId/非数字难度校验、导出空词条）、`InternalDictionaryServiceImplTest`（空历史按 0 计算）、`DictionaryTextParserTest`（空/超大/空内容拒绝、CSV 控制字符清理与超长词丢弃），行覆盖 94.3% → 95.0%；`api-gateway` 补充开放密钥过滤器执行顺序断言，行覆盖 95.3% → 95.8%。

**收尾与暂停（2026-12-12）**：按用户要求停止扩大范围，完成本轮回填后冻结：后端 230 套件 / 1422 用例全绿，JaCoCo 行覆盖 94.1%（9579/10182，阈值 87%），前端 782 用例与 99.2% 行/语句覆盖维持；本轮有效改动按主题分批提交，工作区保持干净。目标自此进入「等待外部输入」暂停状态：staging 容量基线与恢复演练需运维提供目标环境与维护窗口；AI 审核生产凭据需安全/运营提供账号与回调配置；教学机构与商业化定位需产品负责人确认方向与验收口径；在收到新指令前不再自动续跑补测或新功能。

**本轮验证（2026-12-12）**：JDK 22 下后端 `mvn -o test` 全量通过——最新一次为 230 个测试套件 / 1422 用例，0 失败 0 错误 0 跳过（含 2026-12-11 game-core 结算/出题/排行榜/词源五条核心链路、2026-12-12 难度投影、用户资料、实验室目录、登录、内部词库五组服务补测，以及统计服务、IM 长连接、字符统计、用户初始化、应用配置、令牌服务、配置管理、共享库安全/远端客户端、好友链路、chat 会话/发送/撤回、auth MFA/注册、dict 视图/控制器、game-core 字符配置/词源/推荐、内核枚举/响应契约、user-svc 控制器、ai-svc 客户端、网关 API Key 校验/限流、lab 控制器与运行校验、admin 本地/内部/审计入口、game-core 控制器/规则/模型/记录管理入口、词库/鉴权内部入口与 MFA、civ 控制器与启动种子入口、AI 保留清理/内部账号接口、用户头像存储、game-core 规则引擎/对局会话/配置入口、chat 群聊/已读/IM 通知补测、civ 文明树快照/种子编排、auth 登录失败锁定/TOTP、AI 配额/供应商/会话编排补测、lab 实验运行/参数校验、dict 管理/内部词库/文本解析、网关开放密钥过滤器补测）；`deploy/check-coverage.ps1` 实测行覆盖率 94.1%（9579/10182），高于 87% 阈值（保持 7.1 点缓冲），`-MinimumLine 0.99` 可正确失败；前端 `pnpm test` 95 文件 / 782 用例通过，`pnpm run test:coverage` 行/语句覆盖 99.2%、函数 97.96%（阈值 93%/93%/92%），`pnpm run build`（含 `tsc --noEmit`）通过。

**仍未变化的事实**：游戏运行态配置已统一读取（平台→模式→用户，`GET /api/v1/game/config/effective`）；系统参数/配置模板/用户侧配置载体仍多且未统一读取，模板无版本；规则缓存已支持跨实例失效（Redis Pub/Sub `game:rule-config:invalidate`，事务提交后广播，Redis 故障降级为本实例生效）；文件仅统一契约，存储仍为本地盘、未接对象存储/统一下载入口；备份/容灾/回滚手册已补，本地临时实例已完成数据层与服务层恢复演练，staging 目标环境演练待执行；计费/配额/客服未做；统计双源已建字典，历史派生数据已提供重算脚本（`deploy/migrations/005-recompute-user-summary.sql`，待目标环境执行）。
