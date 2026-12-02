# superTyping 文档整理与更新执行计划

> 状态：待执行（P0 起）。本文档是执行计划本身，执行时按阶段推进，每阶段独立可提交。

## 0. 扫描现状结论（计划前提）

全仓共 **37 个 Markdown 文件**（排除 node_modules/target/.git/dist 等），分散在 **6 处**，已出现明显问题：

1. **文档根不唯一**：`docs/`、`app-64/docs/`、`typingGame/docs/`、`typingGame/DB/`、仓库根、`.trae/documents/` 六处并存。
2. **历史/快照类与现状类混杂**：`docs/` 下 11 个 `*-plan / *-report / *-audit` 类历史文档与权威现状文档并列，虽有 `README.md` 索引做了初分，但物理上未隔离。
3. **根目录有两份已合并的冗余规范**：`项目公共约束.md`、`AI通用公共组件编码约束规范.md` 已整合进 `.trae/rules/project-rules.md`，属重复源。
4. **后端架构类文档 5 份重叠**：`backend-architecture.md`（旧单体）、`production-architecture.md`（现状）、`backend-structure-spec.md`（权威）、`backend-structure-audit-and-plan.md`（进度）、`architecture-migration-notes.md`（迁移备注），易内容冲突。
5. **接口文档散落三处**：`app-64/docs/API.md`、`typingGame/docs/internal-call-map.md`、`docs/frontend-backend-integration.md`。

## 1. 文档全量扫描范围

### 1.1 遍历路径（4 个扫描根）

| 根 | 路径 | 性质 |
|---|---|---|
| R1 总文档中心 | `a:\project\IDEA_java\superTyping\docs\` | 统一文档根 |
| R2 前端文档 | `a:\project\IDEA_java\superTyping\app-64\docs\` | 前端模块文档 |
| R3 后端文档 | `a:\project\IDEA_java\superTyping\typingGame\docs\` + `typingGame\DB\` | 后端模块文档 |
| R4 零散根目录 | 仓库根、各子模块根、`.trae\documents\` | 待归拢的零散文件 |

### 1.2 扫描文件类型
- 主类型：`*.md`
- 兼容类型：`*.markdown`、`*.mdown`（若存在）
- 关联资源：文档内引用的图片/附件（记录相对路径，校验其是否真实存在）

### 1.3 排除规则（不纳入管理）
- 依赖目录：`node_modules`、`.pnpm`、`.ignored`
- 构建产物：`dist`、`build`、`target`、`out`
- VCS/IDE：`.git`、`.idea`、`.vscode`
- 规则/指令（非文档，另行维护，不动）：`.trae\rules\project-rules.md`、`AGENTS.md`
- 日志、锁文件、临时文件

### 1.4 当前扫描结果清单（37 文件，作为首轮基线）

**R1 `docs/`（21 个）**：README.md、math-model.md、genetic-algorithm.md、frontend-backend-integration.md、production-architecture.md、cloud-native-evolution-plan.md、backend-architecture.md、backend-structure-audit-and-plan.md、code-refactoring-plan.md、design-patterns.md、function-implementation-audit.md、admin-fix-plan.md、admin-fix-report.md、overnight-im-plan.md、project-flow.md、app-integration-guide.md、lab/run-snapshot.md、ui-redesign/README.md、workbench/app-manifest.md、workbench/extension-playbook.md

**R2 `app-64/docs/`（2 个）**：API.md、prd.md（另含 `app-64/README.md`）

**R3 后端（6 个）**：`typingGame/docs/` 的 backend-structure-spec.md、internal-call-map.md、smoke-report.md、architecture-migration-notes.md；`typingGame/DB/` 的 数据库设计说明文档.md、cross-schema-foreign-keys.md（另含 `typingGame/README.md`）

**R4 零散（8 个）**：根 README.md、项目公共约束.md、AI通用公共组件编码约束规范.md、`.trae/documents/` 的 workbench-evolution-plan.md、im-major-upgrade-plan.md、dead-code-scan-2026-12-01.md

## 2. 文档分类体系设计

### 2.1 分类维度（8 类，贴合打字游戏业务）

| 编号 | 分类 | 归属标准 | 目标目录 |
|---|---|---|---|
| C1 | 总览与需求 | 项目介绍、产品需求、业务流程 | `docs/overview/` |
| C2 | 架构与设计 | 后端架构、微服务、设计模式、演进方案 | `docs/architecture/` |
| C3 | 领域与算法 | 难度模型、遗传算法、Lab 快照等核心算法 | `docs/domain/` |
| C4 | 接口与联调 | 对外 API、内部调用图谱、前后端联调 | `docs/api/` |
| C5 | 数据库 | 库表设计、跨库外键、迁移说明 | `docs/database/` |
| C6 | 部署与运维 | 本地/生产启动、冒烟、容器、CI | `docs/deploy/` |
| C7 | 前端 UI 与接入手册 | UI 设计系统、workbench 接入 | `docs/frontend/` |
| C8 | 历史归档 | 已完成的 plan/report/audit/migration | `docs/archive/` |

### 2.2 现状文档 → 分类映射（物理落位）

| 分类 | 归入文档 |
|---|---|
| C1 overview | `prd.md`、`project-flow.md` |
| C2 architecture | `production-architecture.md`、`cloud-native-evolution-plan.md`、`design-patterns.md`、`backend-structure-audit-and-plan.md` |
| C3 domain | `math-model.md`、`genetic-algorithm.md`、`lab/run-snapshot.md` |
| C4 api | `API.md`、`frontend-backend-integration.md`、`internal-call-map.md` |
| C5 database | `数据库设计说明文档.md`、`cross-schema-foreign-keys.md` |
| C6 deploy | 根 `README.md`（跑起来）、`smoke-report.md` |
| C7 frontend | `ui-redesign/README.md`、`app-integration-guide.md`、`workbench/app-manifest.md`、`workbench/extension-playbook.md` |
| C8 archive | `backend-architecture.md`（旧单体）、`code-refactoring-plan.md`、`function-implementation-audit.md`、`admin-fix-plan.md`、`admin-fix-report.md`、`overnight-im-plan.md`、`architecture-migration-notes.md`、`项目公共约束.md`、`AI通用公共组件编码约束规范.md`、`.trae/documents/*` 的 3 个 plan |

### 2.3 就地保留（不物理移动，仅索引链接）

- `typingGame/docs/backend-structure-spec.md` —— 项目规则与 AGENTS.md 强引用此路径，且是后端唯一权威规范，**就地保留**。
- `typingGame/README.md`、`app-64/README.md` —— 模块级 README，就地保留，总索引链接。

## 3. 内容校验更新规则

### 3.1 校验依据（5 个事实源，逐一对照）

| 依据 | 校验对象 |
|---|---|
| 实际代码 | 目录结构、类/包名、方法签名、枚举值 |
| 已上线功能 | 功能实现审计、前端页面、游戏流程 |
| 配置参数 | `application*.yml`、`game_rule_config` 种子、`rule_config.config_json` 字段默认值 |
| 接口定义 | Controller 路由、DTO 字段、网关 `PrefixPath`、`internal` 边界 |
| 部署流程 | `deploy/*.ps1`、Flyway `V1__init.sql`、`README` 启动命令、端口/context-path |

### 3.2 逐类核对要点（示例）

- **C3 难度模型**：核对 `DifficultyEngine`/`DifficultyRule` 新字段 `keystrokeReference=20.0`、`coldStartStepMultiplier=2.0`、`timeDecayPerDay=0.05`、`timeDecayFloor=0.8` 是否与 `math-model.md` 完全一致。
- **C4 接口**：核对 `API.md` 是否与各服务 Controller 当前路由一致；`internal-call-map.md` 是否与 `support/client` 调用链一致。
- **C6 部署**：核对启动命令、端口、JDK 版本（`jdk-22`）、`mvn -o` 离线命令、PowerShell 5.1 BOM 要求。
- **C2 架构**：核对服务清单（api-gateway/user-svc/auth-svc/game-core-svc/chat-svc/dict-svc/ai-svc/lab-svc/admin-svc + libs/kernel+security），确保无"已删 common"等过时描述。

### 3.3 更新操作规范
- **修正过时**：旧单体描述、旧端口、旧前缀 `/typingWord`、已删模块 `common`、旧字段名。
- **补充缺失**：新服务、新接口、新配置、新增的校验/测试命令。
- **更新路径/版本**：文件路径、命令、JDK/Node 版本、依赖版本。
- **删除冗余**：根目录两份已合并规范 → 归档并标注"已合并进 `.trae/rules/project-rules.md`"。
- 每处改动**同步更新 `docs/README.md` 索引与分类状态标注**。

## 4. 目录结构重构方案

### 4.1 目标目录树

```
docs/
├── README.md              # 唯一总索引（分类导航 + 状态标注 + 写作约定）
├── overview/              # C1 总览与需求
├── architecture/          # C2 架构与设计
├── domain/                # C3 领域与算法
├── api/                   # C4 接口与联调
├── database/              # C5 数据库
├── deploy/                # C6 部署与运维
├── frontend/              # C7 前端 UI 与接入手册
└── archive/               # C8 历史归档（按 年份-主题 命名）
```

### 4.2 文件命名规范
- 现状类：主题英文小写短横线（`math-model.md`、`backend-structure-spec.md`）。
- 历史归档：`{YYYY-MM}-{主题}-{plan|report|audit}.md`，便于按时间排序。
- 禁止再新增"阶段 N"式补丁文档（沿用现有写作约定）。

### 4.3 索引文档规则
- `docs/README.md` 为**唯一入口**，按 C1–C8 分节，每篇标注：路径、一句话内容、**状态（现状/历史）**、最后更新依据。
- 就地保留的后端/前端 README 通过相对链接登记到索引。
- 每篇文档头部统一加状态标记（`> 现状 / 历史存档`），与索引一致。

### 4.4 移动策略（最小破坏）
- **物理移动**：仅 `docs/` 内的现状/历史文档重排到分类子目录，并用 `git mv` 保留历史。
- **就地保留**：`typingGame/docs/`、`typingGame/DB/`、`app-64/docs/` 的模块文档不动（避免破坏规则/CI 引用），仅由总索引链接。
- **跨目录引用**：移动后统一检查并修正所有相对链接与 `file:///` 引用。

## 5. 执行时间节点拆分（阶段 + 交付物）

| 阶段 | 内容 | 交付物 |
|---|---|---|
| P0 冻结基线 | 完成 37 文件清单归档、生成当前状态快照、git 提交前状态确认 | `docs/README.md` 状态基线 + 扫描清单 |
| P1 分类归档 | 按 §2 映射，`git mv` 归位 C1–C8，建好分类子目录与空索引骨架 | 新目录树 + 初版总索引 |
| P2 内容校验 | 按 §3 逐篇对照代码/配置/接口/部署，产出"待修正清单" | 每篇文档的《核对结论 + 修改点清单》 |
| P3 内容更新 | 依清单逐篇修正/补充/更新/删除，同步更新索引状态标注 | 更新后的全部文档 + 更新日志 |
| P4 校验复核 | 链接检查、内容冲突检查、命令可复现验证（`mvn -o test` / `pnpm run build` 抽查） | 校验报告（见 §6） |
| P5 最终归档 | 处理根目录冗余规范、`.trae/documents` 归档决策，确认 git 状态只含本次改动 | 最终目录结构 + 总索引 + 提交 |

> 每阶段独立可提交（遵循"一次提交只做一件事"），P2/P3 可分批提交。

## 6. 质量校验标准（验收规则）

1. **无冗余重复**：同一主题只保留一份权威现状文档，历史版本全部入 `archive/` 且标注状态。
2. **无内容冲突**：架构/接口/配置类文档与权威源（`backend-structure-spec.md`、Controller 代码、`application*.yml`）逐项一致，无相互矛盾。
3. **链接全部可跳转**：所有相对链接、`file:///` 引用、锚点经脚本校验 100% 有效，无死链。
4. **操作步骤可复现**：文档中的每条命令在 Windows PowerShell 5.1 下可执行；启动/构建/迁移命令与 `deploy/` 脚本一致。
5. **路径与版本准确**：文件路径、端口、context-path、JDK/Node 版本与代码/配置实际值一致。
6. **状态标注清晰**：每篇文档可一眼区分"现状/历史"，索引与实际落位一致。
7. **编码合规**：所有改动文件 UTF-8（涉及 PowerShell 脚本为 UTF-8 带 BOM），无乱码。
8. **改动边界克制**：只动文档，不触碰代码、规则、`.trae/rules/project-rules.md`、`AGENTS.md`。

## 执行记录

- [x] P0 冻结基线
- [x] P1 分类归档
- [x] P2 内容校验
- [x] P3 内容更新
- [ ] P4 校验复核
- [ ] P5 最终归档

> P0 基线说明：执行时工作区存在与本次整理无关的未提交改动（`app-64/index.html`、`app-64/public/favicon.png`、`app-64/src/workbench/apps/typing.tsx`、`app-64/public/images/logo/keydom-icon-1024.png`、`docs/brand/`）。本次整理**不触碰、不提交**这些文件，各阶段提交仅显式 `git add` 文档相关路径。
> P1 落位：docs/ 内 19 个文档按 C1–C8 归入 `overview/ architecture/ domain/ api/ frontend/ archive/`，重写 `docs/README.md` 为总索引，并修正跨文档链接（根 README、backend-structure-spec、prd、app-manifest、extension-playbook）。
