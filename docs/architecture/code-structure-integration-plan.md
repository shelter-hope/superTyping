# 代码结构整合与分离方案（含执行计划）

> 文档状态：现状 + 规划 + 执行记录
> 评估对象：`app-64`（React 前端）与 `typingGame`（Spring Boot 微服务）
> 评估方式：仓库静态代码、配置、测试与调用关系诊断；不修改业务行为
> 关联文档：[产品能力与成熟度评估](product-maturity-and-roadmap.md)（产品视角）、[后端结构规范](../../typingGame/docs/backend-structure-spec.md)（唯一权威）
> 说明：文中「事实」均可通过所列文件复核；「推测」单独标注，需业务方确认

---

## 0. 结论先行

项目已经完成「服务拆分」和「前端应用拆分」，当前主要矛盾不再是“有没有分层”，而是：

1. **公共能力复制到各服务**：4 份 `UserProfileClient`、9 份 `SecurityConfig`、10 份 `ArchitectureTest`、2 份 `RestTemplateConfig`、28 份 `application*.yml`。
2. **少数服务内部仍有跨域聚合**：`game-core` 的 `InternalAdminController` 跨 5 个域；`GameConfigServiceImpl` 承担配置、推荐、会话三类职责。
3. **边界归属不清**：`auth-svc` 承载工作台应用目录；`chat-svc` 把 IM 传输与消息业务混排；前端 `social.ts` 混合 3 个后端域。
4. **前端同一业务存在双实现**：AI 对话有 `components/ai/AIChatInterface` 与 `features/aichat` 两套；管理后台 17 个组件各自实现表格/分页/弹窗。

**执行策略**：先建护栏（共享测试基类 + CI），再整合公共能力（客户端/安全/配置），最后做边界分离（管理端、IM 传输、工作台目录），避免一次性大爆炸改造。

---

## 1. 代码地图

### 1.1 前端入口与调用链

```text
app-64/src/
├── main.tsx → App.tsx → routes.tsx
│                      └── workbench/buildRoutes.tsx → workbench/registry.ts
│                            └── workbench/apps/{typing,lab,civ,social,ai,admin}.tsx
│                                  └── pages/*.tsx（只做页面编排）
├── features/   # 领域逻辑：aichat / im / game / lab / civ / admin / social / settings
├── components/ # ui(shadcn) / common(壳层) / admin(17 个管理面板) / civ / game / ai
├── services/   # 唯一 HTTP 层：auth/user/game/social/ai/lab/civ/dictionary/stats/admin/workbench
├── db/client.ts# 唯一 axios 实例与拦截器
├── game/       # 非 React 引擎：GameEngine / AdaptiveSystem / Monster / InputHandler
├── contexts/   # AuthContext 等跨应用状态
└── types/      # database.ts（手写 DTO 镜像）
```

调用方向：`pages → features → services → db/client → 网关 8080`。前端只有 `db/client.ts` 直接依赖 axios，分层未出现大面积破窗。

### 1.2 后端服务与入口

| 服务 | 端口 | context-path | 启动类 | 主要职责 |
|---|---|---|---|---|
| api-gateway | 8080 | — | [GatewayApplication.java](../../typingGame/api-gateway/src/main/java/com/typinggame/gateway/GatewayApplication.java) | 路由、CORS、限流、`/internal/` 404 屏蔽 |
| user-svc | 8081 | `/user-svc` | [UserServiceApplication.java](../../typingGame/user-svc/src/main/java/com/typinggame/user/UserServiceApplication.java) | 用户资料、好友关系、每日统计 |
| game-core-svc | 8082 | `/game-core-svc` | [GameCoreServiceApplication.java](../../typingGame/game-core-svc/src/main/java/com/typinggame/game/GameCoreServiceApplication.java) | 对局、记录、统计、模型、排行榜、规则/词源 |
| ai-svc | 8083 | `/ai-svc` | [AiServiceApplication.java](../../typingGame/ai-svc/src/main/java/com/typinggame/ai/AiServiceApplication.java) | AI 会话、训练摘要 |
| chat-svc | 8084 | `/chat-svc` | [ChatServiceApplication.java](../../typingGame/chat-svc/src/main/java/com/typinggame/chat/ChatServiceApplication.java) | 消息、群、贴纸、附件、WebSocket |
| admin-svc | 8085 | `/admin-svc` | [AdminServiceApplication.java](../../typingGame/admin-svc/src/main/java/com/typinggame/admin/AdminServiceApplication.java) | BFF 代理 + 操作日志 |
| lab-svc | 8086 | `/lab-svc` | [LabServiceApplication.java](../../typingGame/lab-svc/src/main/java/com/typinggame/lab/LabServiceApplication.java) | 算法目录、预设、实验快照 |
| dict-svc | 8087 | `/dict-svc` | [DictServiceApplication.java](../../typingGame/dict-svc/src/main/java/com/typinggame/dict/DictServiceApplication.java) | 系统/自定义词库与词条 |
| auth-svc | 8088 | `/auth-svc` | [AuthServiceApplication.java](../../typingGame/auth-svc/src/main/java/com/typinggame/auth/AuthServiceApplication.java) | 凭证、JWT、远程应用票据、工作台目录 |
| civ-svc | 8089 | `/civ-svc` | [CivServiceApplication.java](../../typingGame/civ-svc/src/main/java/com/typinggame/civ/CivServiceApplication.java) | 文明树公开只读快照 |

### 1.3 依赖与数据流

```text
浏览器
  └─▶ api-gateway:8080（PrefixPath=/<svc>，与各服务 context-path 配对）
        ├─▶ auth-svc ──internal──▶ user-svc（按用户名/ID 查档案、建用户、刷新登录时间）
        ├─▶ user-svc ──internal──▶ game-core-svc（注册引导初始化）
        ├─▶ game-core-svc ──internal──▶ dict-svc（抽词）
        │                  └─internal──▶ user-svc（档案校验、对局汇总回写、每日统计）
        ├─▶ chat-svc ──internal──▶ user-svc（档案批量查询、好友校验）
        ├─▶ ai-svc ──internal──▶ game-core-svc / user-svc（统计数据、档案）
        ├─▶ admin-svc ──internal──▶ 各服务 /api/v1/internal/admin/**
        └─▶ lab-svc / civ-svc（基本自治，无跨服务写）
```

- 编译期共享：各服务依赖 `libs/kernel`（契约、异常、枚举）与 `libs/security`（JWT 过滤器）。
- 运行期跨服务：`support/client/**` → `/api/v1/internal/**`；网关对含 `/internal/` 的路径一律 404。
- 数据：每服务独立 schema、独立 Flyway；`ddl-auto=validate`。

---

## 2. 现状诊断（代码级）

### 2.1 功能缺口

| 缺口 | 证据 | 影响 |
|---|---|---|
| 趋势页缺少逐局序列接口 | ~~[backend-structure-audit-and-plan.md](backend-structure-audit-and-plan.md#L329) 明确记录“另立待办”~~ **已由 B10 补齐**：`GET /api/v1/stats/round-trend` | 已支持单局复盘视图 |
| 文明树只有全量快照 | [CivController.java](../../typingGame/civ-svc/src/main/java/com/typinggame/civ/controller/CivController.java) 仅 `GET /api/v1/civ/tree` | 节点增长后首屏体积线性增长，无增量/缓存/服务端搜索 |
| 无 CI 门禁 | 审计文档 L5 未完成 | 重构期依赖人工执行 `mvn -o test` |
| 无 OpenAPI 生成的客户端/类型 | 后端已启用 springdoc，前端类型为手写 [database.ts](../../app-64/src/types/database.ts) | 字段变更靠人肉同步 |

### 2.2 结构问题

- `chat-svc` 同时存在 `service/application`、`service/friends`、`support/im`、`support/storage`，与 7 包模板不一致（[SendMessageService.java](../../typingGame/chat-svc/src/main/java/com/typinggame/chat/service/application/SendMessageService.java)）。
- `civ-svc` 没有 `support` 与 `service/impl`，新服务未完全遵循既有模板。
- `game-core-svc` 承载 `game/record/stats/model/leaderboard` 五个域，共 122 个 Java 文件，是体量与职责集中度最高的服务。

### 2.3 耦合问题

- **跨服务客户端按服务复制**：4 份 `UserProfileClient`（game/chat/auth/ai），配置键、超时、降级语义各不相同；auth 用 `Map` 传 JSON，其余用 kernel DTO。
- **安全策略按服务复制**：9 份 `SecurityConfig`，白名单已出现漂移（`user-svc` 放行 `/api/public/**`、`/uploads/**` 与 internal users/friends；`chat-svc` 放行 `/ws`；`user-svc` 开启 `@EnableMethodSecurity`，`chat-svc` 未开启）。
- **管理端链路三处耦合**：5 组 `InternalAdminController/Service/Impl` + `admin-svc` 的 `AdminRoutes` 路由表 + 前端 17 个管理组件。

### 2.4 重复问题（可量化）

| 重复对象 | 份数 | 位置 |
|---|---|---|
| `SecurityConfig` | 9 | 各服务 `config/SecurityConfig.java` |
| `ArchitectureTest` | 10 | 各服务 `src/test/.../archtest/ArchitectureTest.java` |
| `UserProfileClient` | 4 | `game/chat/auth/ai` 的 `support/client/` |
| `InternalAdminController/Service/Impl` | 5 组 | `ai/chat/dict/game/user` |
| `RestTemplateConfig` | 2 | `ai-svc`、`game-core-svc` |
| `application*.yml` | 28 | 每服务 2–3 份，端口/context-path/flyway/springdoc 重复 |

### 2.5 边界问题

- **工作台应用目录已迁出 `auth-svc`**（B7 已完成）：清单与角色过滤归 `admin-svc` 的 `RemoteAppCatalogService`，网关 `/api/v1/workbench/**` 指向 `admin-svc`；auth-svc 只保留认证与远程应用票据。
- **`admin-svc` 是干净 BFF**：[AdminProxyController.java](../../typingGame/admin-svc/src/main/java/com/typinggame/admin/controller/AdminProxyController.java) 只做转发与操作日志，应保持此边界。
- **前端 `social.ts` 混合 3 个后端域**：好友（user-svc）、消息/群/贴纸/附件（chat-svc）、未读数/通知，44 个导出函数集中在一个文件。

### 2.6 扩展性问题

- [InternalAdminController.java](../../typingGame/game-core-svc/src/main/java/com/typinggame/game/controller/InternalAdminController.java) 14.6KB，跨多域聚合，新增管理能力会持续膨胀。
- `GameConfigServiceImpl` 23.1KB、6 个公开方法，配置/推荐/会话职责混在一起。
- 前端 `ChatPage.tsx` 24.7KB、`HomePage.tsx` 19.4KB、`PreparePage.tsx` 22.3KB。
- 测试覆盖不均：`game-core` 122 文件 / 10 个测试类，`civ-svc` 19 文件 / 2 个测试类，`auth-svc` 30 文件 / 4 个测试类。

---

## 3. 需要整合的清单

| # | 对象 | 问题 | 整合方式 | 收益 | 风险 | 优先级 |
|---|---|---|---|---|---|---|
| I1 | 4 份 `UserProfileClient` | 逻辑重复、降级语义不一致、配置键分散 | 新增 `libs/remote`，提供统一客户端与 `failOpen/failClosed` 策略；统一 `user-svc` base-url 配置键 | 改一处全服务生效；降级策略显式化 | 中：auth 为 fail-closed，不能误改 | P0 |
| I2 | 9 份 `SecurityConfig` | 基础链路重复、白名单漂移 | `libs/security` 提供 `SecurityChainFactory`，各服务只声明 `permitPaths` 与 methodSecurity 开关 | 新增服务不再复制 50 行；策略可审计 | 低 | P0 |
| I3 | 10 份 `ArchitectureTest` | 同一套 ArchUnit 规则复制 10 次 | 新增 `libs/testing` 的 `AbstractArchitectureTest`，各服务只传包名 | 规则升级一次生效 | 低 | P1 |
| I4 | 2 份 `RestTemplateConfig` | 超时策略不一致 | 统一到 `libs/remote` 自动配置，超时可覆盖 | 跨服务调用行为一致 | 低 | P1 |
| I5 | 5 组 InternalAdmin 三件套 | 分页/过滤样板重复，路由需与 `AdminRoutes` 手工对齐 | 统一查询契约与 `AdminPageSupport` 用法；增加路由一致性测试 | 新增端点不再靠记忆同步 | 中：测试需读取兄弟模块 | P1 |
| I6 | 前端 `services/social.ts` | 好友/消息/群/贴纸/附件/通知混在一个文件 | 拆为 `friends.ts`（user-svc）与 `im.ts`（chat-svc） | 域边界清晰 | 低（机械拆分） | P1 |
| I7 | 前端 AI 双实现 | `components/ai/AIChatInterface` 与 `features/aichat/*` 两套 | 保留 `features/aichat` 为唯一内核，增加 `mode: 'coach' \| 'chat'` | 消息渲染/流式/错误态只维护一份 | 中：需保留训练摘要入口 | P1 |
| I8 | 17 个管理组件 | 各自实现表格、分页、弹窗、loading | 抽取 `AdminDataTable` + `useAdminQuery` | 管理页开发量下降 | 中：一次改造面较大 | P2 |
| I9 | 前端类型 | `database.ts` 手写镜像，服务文件又自带类型 | 短期按域拆 `types/*.ts`；中期用 OpenAPI 生成 | 字段变更可被类型检查发现 | 中：需引入生成流程 | P2 |
| I10 | 28 份 `application*.yml` | 端口、context-path、flyway、springdoc 重复 | 抽公共 `application-common.yml` 或启用 Nacos 配置中心 | 新服务配置量下降 | 低 | P2 |

---

## 4. 需要分离的清单

| # | 对象 | 问题 | 分离方式 | 目标边界 | 风险 | 优先级 |
|---|---|---|---|---|---|---|
| S1 | `game-core` InternalAdmin 聚合 | 14.6KB controller 跨多域 | 按域拆为 `record/stats/model/leaderboard` 各自的 internal admin controller + service | 每个域只改自己的管理端点 | 中：路径需保持兼容 | P1 |
| S2 | `GameConfigServiceImpl` | 配置/推荐/会话混在一起 | 拆为 `CharacterConfigService`、`RecommendationService`、`SessionService`，原类保留门面 | 规则变化不影响会话生命周期 | 中：需先补特征测试 | P1 |
| S3 | `chat-svc` IM 传输与业务 | `support/im`、`service/application`、`service/friends` 混排 | 明确 transport（WS/ticket/存储）与 application（消息编排）两层，统一到 7 包模板 | 换传输层不影响消息业务 | 中：WS 链路需回归 | P1 |
| S4 | `auth-svc` 工作台目录 | 认证服务内含应用清单配置 | 迁移到 `admin-svc` 或独立 `workbench-svc`；auth 只保留票据 | auth 只对身份负责 | 中：网关与前端需同步 | P1 |
| S5 | `civ-svc` 种子写入 | 启动 Runner 在空库时灌数据（[CivSeedRunner.java](../../typingGame/civ-svc/src/main/java/com/typinggame/civ/config/CivSeedRunner.java)） | 内容走版本化迁移或管理端导入；启动只读 | 内容变更不依赖重启 | 中：内容体量大 | P2 |
| S6 | 前端 `ChatPage` | 24.7KB，页面做会话编排/录制/贴纸/转发/群管理 | 继续下沉到 `features/im`，页面只保留布局与路由参数 | 页面只编排 | 低 | P1 |
| S7 | 前端 `PreparePage` / `HomePage` | 22.3KB / 19.4KB，配置选择与展示逻辑在页面 | 抽出 `features/game/prepare` 与 `features/home` 的纯函数/hooks | 页面可测、可复用 | 低 | P2 |
| S8 | `libs/kernel` 跨域 DTO | 8 个域 DTO 与 `common.admin/exception/im` 混在一个库 | 短期保持；中期拆 `contracts` 子模块或 OpenAPI 生成 | 契约变化可追踪 | 中：包名迁移面大 | P2 |

---

## 5. 目标架构

### 5.1 后端目标形态（最小改动版）

```text
typingGame/
├── libs/
│   ├── kernel/            # 跨服务契约：ResultMessage、异常、枚举、共享 DTO
│   ├── security/          # JWT 过滤器 + SecurityChainFactory（新增）
│   ├── remote/            # 新增：RestTemplate 自动配置 + 标准客户端
│   └── testing/           # 新增：AbstractArchitectureTest
├── api-gateway/
├── auth-svc/              # 只负责凭证、令牌、票据
├── user-svc/
├── game-core-svc/
│   └── domain/{game,record,stats,model,leaderboard}/
├── ai-svc/
├── chat-svc/              # transport / application 两层显式化
├── dict-svc/
├── lab-svc/
├── civ-svc/               # 只读；补 support/cache；种子版本化
├── admin-svc/             # BFF：代理 + 操作日志 +（承接）工作台目录
└── deploy/
```

依赖方向不变：

```text
gateway → 各服务（HTTP）
服务 → libs/kernel（契约）
服务 → libs/security（认证）
服务 → libs/remote（跨服务调用）
admin-svc → 各服务 /api/v1/internal/admin/**
```

### 5.2 前端目标形态

```text
app-64/src/
├── workbench/        # 应用 manifest（保持）
├── pages/            # 只编排：路由参数、布局、feature 装配
├── features/
│   ├── aichat/       # 唯一 AI 对话内核（coach/chat）
│   ├── im/           # 消息、会话、附件、群管理
│   ├── game/         # 对局运行时与结算
│   ├── lab/          # 算法插件
│   └── civ/          # 布局/相机纯逻辑
├── components/
│   ├── admin/common/ # AdminDataTable、查询 hooks
│   └── ui/           # shadcn 基础组件
├── services/         # 按后端域：friends.ts / im.ts / game.ts / admin.ts ...
└── types/            # 按域拆分（user/game-record/stats/dict/chat/ai/admin/game-config）；OpenAPI 生成仅评估
```

---

## 6. 执行计划

### 6.1 任务清单

| ID | 任务 | 类型 | 优先级 | 工作量 | 依赖 | 验收标准 | 状态 |
|---|---|---|---|---|---|---|---|
| B1 | `libs/remote`：统一 RestTemplate 与 `UserProfileClient` | 重构 | P0 | M | 无 | 4 个服务改用统一客户端；auth 仍 fail-closed；`mvn -o test` 通过 | 已完成 |
| B2 | `libs/security`：`SecurityChainFactory` | 重构 | P0 | M | 无 | 9 个服务配置行数显著下降；白名单差异显式声明 | 已完成 |
| B3 | `libs/testing`：`AbstractArchitectureTest` | 重构 | P1 | S | 无 | 10 个测试类改为继承；规则只维护一份 | 已完成 |
| B4 | `game-core` internal admin 按域拆分 | 重构 | P1 | M | 现有测试 | 原有 URL 全部可用；新增域端点不改巨型 controller | 已完成 |
| B5 | `GameConfigServiceImpl` 拆用例类 | 重构 | P1 | M | 补特征测试 | 行为不变；单类 < 400 行 | 已完成 |
| B6 | `chat-svc` transport/application 分层 | 重构 | P1 | M | WS 冒烟 | 包结构与 7 包模板一致；IM 收发回归 | 已完成 |
| B7 | 工作台目录迁出 `auth-svc` | 重构 | P1 | M | 前端清单对齐 | `/api/v1/workbench/apps` 行为不变；auth 仅剩认证/票据 | 已完成 |
| B8 | `admin-svc` 路由一致性测试 | 测试 | P1 | S | B4 | `AdminRoutes` 每条路径能找到对应端点 | 已完成（不依赖 B4，先固化现状） |
| B9 | `civ-svc` 种子版本化 + 只读缓存 | 重构/新增 | P2 | M | 无 | 多实例启动不重复灌库；快照接口有缓存 | 已完成 |
| B10 | 趋势页逐局序列接口 | 新增 | P1 | M | 无 | 新增序列 API；趋势页可切换逐局/聚合 | 已完成 |
| F1 | 前端 AI 对话合并 | 重构 | P1 | M | 无 | 仅保留 `features/aichat`；教练模式入口不变 | 已完成 |
| F2 | `services/social.ts` 拆分 | 重构 | P1 | S | 无 | `friends.ts` / `im.ts` 替换完成；构建通过 | 已完成 |
| F3 | `ChatPage` 逻辑下沉 | 重构 | P1 | M | F2 | 页面 < 300 行；IM 主流程回归 | 已完成 |
| F4 | `AdminDataTable` + `useAdminQuery` | 重构 | P2 | M | 无 | 至少 5 个管理组件接入 | 已完成 |
| F5 | 前端类型按域拆分 / OpenAPI 生成评估 | 重构 | P2 | M | B1 | 类型按域可定位；生成方案有 PoC | 已完成 |
| F6 | `PreparePage`/`HomePage` 逻辑下沉 | 重构 | P2 | S | 无 | 页面只编排；纯逻辑有单测 | 已完成 |
| E1 | CI：后端 `mvn -o test` + 前端 `build/test` | 工程化 | P1 | S | 无 | PR 必须通过双端门禁 | 已完成 |
| E2 | `civ-svc` 补 service 测试 | 测试 | P2 | S | B9 | 空库/脏 JSON/正常三类覆盖 | 已完成 |

### 6.2 推荐实施顺序

- **阶段 0（护栏）**：E1 CI、B3 共享 ArchUnit 基类、为 B5/B6/F1 补特征测试。
- **阶段 1（P0 整合）**：B1 统一客户端、B2 统一安全配置、F2 拆分 `social.ts`。
- **阶段 2（后端分离）**：B4 管理端按域拆分、B6 IM 分层、B7 工作台目录迁出、B8 路由一致性测试。
- **阶段 3（前端收敛）**：F1 AI 合并、F3 `ChatPage` 下沉、F4 管理表格壳、F6 页面逻辑下沉。
- **阶段 4（能力补齐）**：B10 逐局序列、B9 文明树种子版本化与缓存、F5 类型生成 PoC。

### 6.3 验证门禁

```powershell
# 后端（工作目录 typingGame）
mvn -o test

# 前端（工作目录 app-64）
pnpm test
pnpm run build

# 涉及数据库/部署变更
typingGame/deploy/verify-migrations.ps1
typingGame/deploy/smoke.ps1
```

---

## 7. 执行记录

> 每完成一项任务，更新状态（待开始 / 进行中 / 已完成），并记录验证命令与结果。

| 日期 | 任务 | 结果 | 验证 |
|---|---|---|---|
| 2026-12-10 | 文档与计划落地 | 已完成 | 本文件 + 文档索引更新 |
| 2026-12-10 | B3 共享 ArchUnit 基类 | 已完成：新增 `libs/testing`（`AbstractArchitectureTest`），10 个服务测试类改为继承，game-core 仅保留领域分包断言 | `mvn -o -pl libs/testing,admin-svc -am test` 通过（6 条规则实际执行） |
| 2026-12-10 | E1 CI 门禁 | 已完成：新增 `.github/workflows/ci.yml`，后端 `mvn -B test`、前端 `pnpm run test` + `pnpm run build` | 配置文件静态检查；本地以同命令验证 |
| 2026-12-10 | F2 `social.ts` 拆分 | 已完成：拆为 `services/friends.ts`（user-svc）与 `services/im.ts`（chat-svc）；`getWsTicket` 归入 `services/auth.ts`；12 处引用同步更新，删除旧文件 | `pnpm run test`（98 用例通过）、`pnpm run build` 通过 |
| 2026-12-10 | B1 `libs/remote` | 已完成：新增 `UserProfileRemoteClient`（唯一实现，读写失败语义按方法固化）；game/chat/ai/auth 保留同名薄适配器负责注入 RestTemplate 与配置键，配置键统一为 `typinggame.remote.user-svc-base-url` 并兼容旧键 | `mvn -o test` 全量通过 |
| 2026-12-10 | B2 `SecurityChainFactory` | 已完成：`libs/security` 提供链式装配（STATELESS + JWT + OPTIONS + 尾部 authenticated），9 个服务只声明放行清单，白名单顺序与原实现一致 | `mvn -o test` 全量通过（含各服务 ArchitectureTest） |
| 2026-12-10 | 附带修复 | `app-64/pnpm-workspace.yaml` 补齐 `packages: []`，恢复 pnpm 9+ 可执行 | `pnpm --version` / `pnpm run test` 正常 |
| 2026-12-10 | B8 路由一致性测试 | 已完成：新增 `AdminRouteCoverageTest`（3 条断言）：路由样本解析归属、每条路由在目标服务存在端点、每个代理端点路由回声明服务；`/overview/**` 直连不在代理范围故排除；单模块构建读不到兄弟源码时跳过 | `mvn -o -pl admin-svc,civ-svc -am test` 通过（AdminRouteCoverageTest 3/3） |
| 2026-12-10 | E2 `civ-svc` service 测试 | 已完成：新增 `CivTreeServiceTest`（5 用例）覆盖空库空快照、正常映射与 JSON 解析、单条脏 JSON 降级、种子幂等跳过、空库灌种子 | 同上（CivTreeServiceTest 5/5） |
| 2026-12-10 | B4 game-core internal admin 按域拆分 | 已完成：删除 14.6KB 跨域 `InternalAdminController`，拆为 5 个域内 controller（record/stats/model/game/leaderboard）各持原路径，`InternalAdminService` 门面保留并继续委托域内 admin service；URL 与出站结构不变 | `mvn -o -pl game-core-svc -am test` 通过（含 ArchitectureTest 8 条）；`AdminRouteCoverageTest` 反向校验全部端点仍可路由 |
| 2026-12-10 | B6 chat-svc 传输与业务分层 | 已完成：`MessagePolicy`（业务策略）与 `ImEventBus`（下行端口）从 `support.im` 迁到 `service.im`，`support.im` 只留 WebSocket/Redis/会话/票据/限流适配；chat-svc ArchitectureTest 新增 `business_must_not_depend_on_im_transport` 护栏；spec §9.2 同步 | `mvn -o -pl chat-svc -am test` 通过（含新护栏） |
| 2026-12-10 | B5 拆分 `GameConfigServiceImpl` | 已完成：437 行/4 套职责拆为 `CharacterConfigServiceImpl`、`RecommendationServiceImpl`、`NextRoundServiceImpl`、`GameSessionServiceImpl` + `WordSourceSelector`，原类保留为门面转发；`GameConfigController` 与出站结构不变 | `mvn -o -pl game-core-svc -am test` 通过（ArchitectureTest + 10 个测试类） |
| 2026-12-10 | B7 工作台目录迁出 auth-svc | 已完成：`RemoteAppCatalogService`/`RemoteAppProperties`/`WorkbenchAppsController` 及 DTO 迁到 admin-svc，配置键改为 `workbench.remote-apps`；网关 `/api/v1/workbench/**` 改指 `lb://admin-svc`（前端 URL 不变）；auth-svc 删除对应代码与配置，测试随迁 | `mvn -o -pl admin-svc,auth-svc,api-gateway -am test` 通过（RemoteAppCatalogServiceTest 7/7、GatewayRouteConsistencyTest 2/2） |
| 2026-12-10 | B10 趋势页逐局序列 | 已完成：后端新增 `RoundTrendPointDTO`、`StatsService#getRoundTrend` 与 `GET /api/v1/stats/round-trend`（时间范围复用聚合口径、单次分页取最近 N 局、limit 上限 200、仅本人可查）；前端 `stats.ts`、`trendData.ts` 与趋势页新增「聚合/逐局」切换 | `mvn -o -pl game-core-svc -am test` 通过（StatsServiceImplTest 4/4）；`pnpm test` 23 个文件通过、`pnpm run build` 通过 |
| 2026-12-10 | B9 civ-svc 种子版本化 + 只读缓存 | 已完成：新增 `civ_seed_meta`（Flyway V4）与 `CivSeedMeta`/`CivSeedMetaRepository`；种子文件增加 `version`（`civ-tree-v3`），`CivSeedWriter` 先插版本行并 flush 抢唯一键、再写三表，整体单事务，并发实例冲突时回滚跳过；`CivTreeService#tree` 加 `civTree` 快照缓存，`ensureSeed` 灌库后失效缓存；新增 `CivSeedWriterTest`（2 用例）并把 `CivTreeServiceTest` 改为验证 writer 契约与冲突降级（6 用例） | `mvn -o -pl civ-svc -am test` 通过（CivTreeServiceTest 6/6、CivSeedWriterTest 2/2、CivSeedDataTest 7/7、ArchitectureTest 6/6） |
| 2026-12-10 | F1 AI 对话双实现收敛 | 已完成：新增 `features/aichat/CoachChat`（单会话、清空重开），复用 `useConversationMessages` 与 `ChatPanel`；`ChatPanel` 增加可选 `description`/`onClear`，`SUGGESTIONS` 收敛到 `format.ts`；`AIAssistantPage` 改渲染 `CoachChat`，删除 `components/ai/AIChatInterface.tsx`；README 与 API 文档同步为单内核 | `pnpm run build` 通过（typecheck + vite build） |
| 2026-12-10 | F3 ChatPage 下沉 features/im | 已完成：`ChatPage` 从 616 行缩到 14 行，只解析路由参数；新增 `features/im/ChatThread`（会话 hook + 锚点/转发/群管理编排）、`ChatMessageList`（气泡与消息操作）、`ChatComposer`（贴纸/语音/附件/@提及/引用），复用既有 `useChatSession` 与对话框 | `pnpm run build` 通过（typecheck + vite build） |
| 2026-12-10 | F4 管理端表格壳与查询 hook | 已完成：新增 `features/admin/useAdminQuery`（统一分页/筛选/loading、requestId 丢弃过期响应、StrictMode 防重、`refresh(targetPage, targetFilters)` 解决翻页竞态）与 `components/admin/AdminDataTable`（loading/空态/分页统一）；已接入 `SystemParamsManagement`、`LeaderboardManagement`、`CharacterStatsOverview`、`NotificationManagement`（`auto=false` 提交式筛选）、`GameRecordManagement` 共 5 个组件，接口与交互不变 | `pnpm run build` 通过（typecheck + vite build） |
| 2026-12-10 | F6 PreparePage/HomePage 逻辑下沉 | 已完成：`PreparePage` 改为装配层，新增 `features/game/prepare/{modes,glyphs,useCharTypePreference,usePrepareDictionaries,selection}`；`HomePage` 常量迁到 `features/home/content`；新增 `glyphs.test.ts`（5 用例）与 `selection.test.ts`（9 用例）覆盖字符类型映射与开局校验 | `pnpm test` 25 个文件 / 116 用例通过；`pnpm run build` 通过 |
| 2026-12-10 | F5 前端类型按域拆分 / OpenAPI 评估 | 已完成：`types/database.ts`（557 行 / 41 导出）拆为 `user` / `game-record` / `stats` / `dict` / `chat` / `ai` / `admin` / `game-config` 八个域文件，`database.ts` 保留为 `export *` 兼容入口，43 个既有引用零改动；`GameMode` / `CharacterStat` 与 `@/game/types` 同名类型语义不同，刻意不合并；新增 `scripts/openapi-docs.mjs` PoC（直连服务拉取或本地读取 `/v3/api-docs`，支持 `--service/--url/--from-file/--header`），生成物目录已加入 `.gitignore`；结论见 §7.1 | `pnpm run typecheck` 通过；`node --check` + 本地桩服务端到端验证 PoC；`pnpm test` / `pnpm run build` 通过 |

### 7.1 F5 OpenAPI 生成评估结论

**事实**

- 9 个业务服务与 `admin-svc` / `lab-svc` 均配置了 `springdoc.api-docs.path=/v3/api-docs`；实际地址为 `http://localhost:<port>/<context-path>/v3/api-docs`（如 user-svc：`8081/user-svc/v3/api-docs`）。
- 网关（8080）不聚合各服务文档；`admin-svc` / `lab-svc` 的文档路径受 JWT 保护，拉取时需 `--header "Authorization: Bearer <token>"`。
- 前端 `types/*.ts` 为手写 DTO 类型，`types/database.ts` 现为兼容再导出入口。

**PoC**

```powershell
# 1. 后端服务启动后，拉取文档快照（示例：user-svc / game-core-svc）
cd app-64
node scripts/openapi-docs.mjs --service user-svc
node scripts/openapi-docs.mjs --service game-core-svc

# 2. 用标准生成器生成候选类型（不覆盖手写类型）
npx openapi-typescript src/types/generated/user-svc.openapi.json -o src/types/generated/user-svc.d.ts
```

- `scripts/openapi-docs.mjs` 只依赖 Node 内置 `fetch`，不进入 `build` / `test`；已用本地桩服务验证“拉取 → 结构校验 → 落盘”闭环。
- 生成物写入 `src/types/generated/`，已在 `.gitignore` 中排除。

**结论**

- 暂不引入 OpenAPI 代码生成到构建链：会引入运行中服务依赖、生成器版本与 `openapi-typescript` 开发依赖，而当前手写类型规模可控。
- 手写类型仍是唯一权威来源；后端 DTO 变更时，用上述 PoC 生成快照做字段漂移对比，再手工同步 `types/<domain>.ts`。

## 8. 风险与待确认

### 8.1 已由代码证实的事实

- 4 份 `UserProfileClient`、9 份 `SecurityConfig`、10 份 `ArchitectureTest`、5 组 InternalAdmin 三件套、28 份 `application*.yml` 均可在仓库直接定位。
- `auth-svc` 包含工作台应用目录实现；`admin-svc` 是纯 BFF。
- 前端仅 `db/client.ts` 直接使用 axios。
- `civ-svc` 种子以 `seed/civ-tree.json` 为唯一内容来源，`V2__reset_seed_data.sql` 只做清空。

### 8.2 推测与待确认

| 问题 | 影响 | 初步判断 |
|---|---|---|
| 团队规模与重构窗口 | 决定任务颗粒度 | 优先阶段 0–2 |
| 生产部署是否多实例 | 决定 `civ-svc` 种子与缓存方案 | 按多实例设计 |
| 工作台目录归属 | 影响网关与前端联调 | 优先迁 `admin-svc` |
| 文明树内容是否需频繁运营 | 决定 B9 优先级 | 需要运营确认 |
| 是否接受 OpenAPI 代码生成 | 影响构建链 | 已评估：暂不接入构建，手写类型为权威，PoC 仅做漂移核对（见 §7.1） |

---

## 9. 一句话结论

**先整合跨服务公共能力（用户档案客户端、安全配置、架构测试、远程调用超时），再分离服务内部混杂职责（管理端、IM 传输、工作台目录），前端优先消除 AI 双实现与 `social.ts` 域混合；执行顺序为护栏 → P0 整合 → 后端分离 → 前端收敛 → 能力补齐。**
