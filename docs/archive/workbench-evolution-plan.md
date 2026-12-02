# superTyping 平台化改造：统一工作台 + 插件式应用接入 + SSO 实施计划

> 版本：v1.0（2026-12-01）　状态：待评审
> 目标读者：前后端开发、架构评审
> 原则：**基于现有 workbench 机制演进，不推倒重来；每阶段独立可交付、可回滚；改造期间现有功能全程可用**

---

## 一、项目现状梳理与问题诊断

### 1.1 现有功能模块盘点

| 模块 | 前端载体（workbench appId） | 后端服务 | 说明 |
|---|---|---|---|
| 打字游戏 | `typing`（/、/prepare、/game、/result、/trends、/leaderboard、/dictionary） | game-core-svc(8082)、dict-svc(8087) | 核心玩法 + 词库 + 排行榜 |
| 数据统计 | 归属 typing 应用页面 | game-core-svc | 字符统计、趋势、训练建议 |
| AI 助手 | `assistant`（/ai-assistant） | ai-svc(8083) | LLM 对话、训练摘要 |
| 社交/IM | `social`（/friends、/messages、/chat/:friendId、/chat/group/:groupId） | user-svc(8081 好友)、chat-svc(8084) | 单聊/群聊/语音/引用/搜索（2026-12 完成） |
| 群体智能实验室 | `lab`（/lab/**） | lab-svc(8086) | boids/pso/ant-colony/genetic 算法与预设 |
| 设置 | `settings` | user-svc | 个人资料、偏好 |
| 管理后台 | `admin`（/admin/**） | admin-svc(8085) 聚合 + 各服务 /internal/admin | 用户/词库/规则/排行榜管理 |
| 认证 | 未应用化（AuthContext 全局） | user-svc | JWT 签发校验、刷新、吊销（libs/security） |

基础设施：api-gateway(8080) 统一路由；Nacos 注册配置；MySQL 每服务一库（Flyway V1 建库）；Redis；RocketMQ/Zipkin 已部署未接入。

### 1.2 问题诊断（改造动因）

| # | 问题 | 证据 | 影响 |
|---|---|---|---|
| P1 | 前端「应用」边界靠约定不靠框架：manifest 只描述路由与导航，无生命周期、无应用间通信、无独立构建边界；页面直接挂 route，`typing` 应用混装游戏+统计+词库+排行 7 个页面 | `workbench/types.ts` 仅 40 行 | 新应用接入靠复制模式，无法支撑异构应用（如金融）接入 |
| P2 | 后端服务粒度不均：game-core-svc 一个服务承载游戏核心+记录+统计+自适应+模型+排行榜 6 个领域；kernel 存在零引用 DTO/工具类（见 dead-code-scan-2026-12-01.md 11 个候选） | 各服务 controller 清单 | 单服务改动半径大，发布耦合 |
| P3 | 认证与用户耦合：登录/注册/令牌/用户资料/好友全在 user-svc；无独立认证中心，无法为未来第三方应用（金融等）提供统一登录 | user-svc controller 清单 | SSO 缺失，新应用各自造登录或共享 user-svc |
| P4 | 跨服务 internal 调用呈网状：admin-svc 代理 6 服务、chat-svc 读 user-svc、game-core 读 user 等数十条 internal 链路无统一治理视图 | 各服务 support/client | 拆分或迁移时容易漏改 |
| P5 | 工程卫生：根目录无历史 .gitignore（已补）、`.idea` 曾误提交（已清理）、死代码清单已建档未清理 | dead-code-scan-2026-12-01.md | 改造前需干净基线 |
| P6 | RocketMQ/Zipkin 部署未接入：异步能力（如统计落库、通知扇出）仍走同步调用 | docker-compose | 平台化后事件解耦的基础已具备但未用 |

### 1.3 可复用资产（改造地基）

- **前端**：`WorkbenchAppManifest` 协议（id/basePath/homePath/enabled(ctx)/activityProvider）、`registry.ts` 静态注册、`buildRoutes` 别名装配、`activity.ts` 活动流、AuthContext 统一 401 处理、services 域层规范
- **后端**：libs/security（JWT 签发/校验/吊销）、libs/kernel（DTO/全局异常）、GatewayRouteConsistencyTest 与各服务 ArchitectureTest 分层护栏、Flyway 空库门禁、smoke.ps1
- **规范**：`.trae/rules/project-rules.md` 22 章工程约束、backend-structure-spec.md

---

## 二、目标形态与总体架构

### 2.1 目标形态

```
┌────────────────────────── 统一工作台（浏览器） ──────────────────────────┐
│  Shell：启动台 / 全局搜索 / 通知中心 / 账户与 SSO 会话 / 应用管理          │
│  ├─ typing（游戏）   ├─ social（IM）   ├─ assistant（AI）                │
│  ├─ lab（实验室）    ├─ settings       ├─ admin                          │
│  ├─ finance（金融，远程接入）  └─ chat（AI 聊天对话，远程或本地）          │
└──────────────┬──────────────────────────────┬──────────────────────────┘
               │ 同仓应用（模块化）             │ 远程应用（iframe 沙箱/微前端）
               ▼                              ▼
┌──────────────────────────── API 网关 (8080) ────────────────────────────┐
│        路由 / 统一 JWT 校验 / 限流 / internal 屏蔽（现有能力保留）          │
└───┬────────┬────────┬────────┬────────┬────────┬────────┬──────────────┘
    ▼        ▼        ▼        ▼        ▼        ▼        ▼
 auth-svc  user-svc game-core-svc  chat-svc  dict-svc  ai-svc  lab-svc  admin-svc
 (新,SSO)  (瘦身为   (内部领域分包：  (已有)   (已有)   (已有)  (已有)   (聚合代理)
           资料/好友) game/record/stats/
                     leaderboard/model)
```

### 2.2 设计原则（贯穿全部阶段）

1. **演进不重构**：现有 6 应用、8 服务全部保留，改造是「加框架、划边界」，不是重写
2. **模块化优先于拆服务**：后端先做服务内领域分包（包边界+护栏测试），确有独立发布/扩缩需求才升独立服务（YAGNI）
3. **契约先行**：应用接入协议（前端 manifest、后端 internal API、SSO token 语义）先冻结文档再实现
4. **同构同仓、异构沙箱**：React 同栈应用同仓模块化接入；非 React/第三方/强隔离应用（金融）走 iframe 沙箱 + postMessage 桥，微前端（module federation）仅在前者不够时启用

---

## 三、前端架构改造：工作台插件式应用框架

### 3.1 Manifest 协议升级（向后兼容）

现有 `WorkbenchAppManifest` 增量扩展（老字段全部保留，`buildRoutes` 不变）：

```ts
// workbench/types.ts 增量
export type AppLifecycle = {
  onActivate?: (ctx: AppRuntimeCtx) => void | (() => void); // 返回清理函数
  onDeactivate?: () => void;
};
export type RemoteAppEntry = {            // 远程应用（iframe 沙箱）
  entryUrl: string;                       // 应用入口 URL（独立部署）
  allowedOrigins: string[];               // postMessage 白名单
  sandbox: 'iframe';
};
export type WorkbenchAppManifest = {
  // ...现有字段保留
  category?: 'game' | 'social' | 'ai' | 'tool' | 'biz';   // 启动台分组
  permissions?: ('profile' | 'friends' | 'stats' | 'finance' | 'admin')[]; // 声明所需数据域
  lifecycle?: AppLifecycle;
  remote?: RemoteAppEntry;                // 有 remote 则 routes 由桥接路由生成
};
```

### 3.2 注册机制：静态起步、动态演进

- **阶段内（同仓）**：保留 `registry.ts` 静态注册——类型安全、构建期校验，不为动态化而动态化
- **远程应用**：新增 `registry.remote.ts`，从 `/api/v1/workbench/apps`（新增网关聚合端点，见 5.4）拉取远程应用清单合并注册；本地 `apps.remote.local.ts` 覆盖用于开发调试
- **护栏**：新增 `workbench/registry.test.ts`：basePath 冲突检测、order 唯一性、permissions 枚举校验

### 3.3 应用运行时与 Shell

| 能力 | 设计 | 落点 |
|---|---|---|
| Shell 骨架 | 启动台（按 category 分组的应用宫格，数据源 `enabledApps(ctx)`）、全局搜索（复用 activity + 应用内搜索注册）、通知中心（IM GROUP_SYNC/系统通知）、账户菜单 | 新增 `components/common/workbench-shell/`（现有顶栏改造为其一部分） |
| 应用生命周期 | `useAppLifecycle(manifest)`：路由进入 basePath 时 onActivate，离开时 onDeactivate；默认无钩子（现有应用零改动） | `workbench/useAppLifecycle.ts` |
| 应用间通信 | 事件总线 `wbBus.emit/on(appId, event)`（类型化、页面卸载自动清理）；禁用全局可变共享，跨应用数据一律走 services 重新拉取 | `workbench/bus.ts` |
| 状态边界 | 各应用状态只在 `features/<app>/` 内；跨应用仅 AuthContext（现有）+ wbBus 事件 | 规范入 rules |
| 远程应用桥 | `RemoteAppHost`：iframe 挂载 + `postMessage` 握手（token 短期票据、用户上下文、主题）、高度自适应、路由同步（`#/path` 哈希透传） | `workbench/RemoteAppHost.tsx` |

### 3.4 UI/UX 设计要点

- 启动台为一级入口（`/apps`），原顶栏保留「当前应用内导航」语义（appNav 不变）；窄屏侧抽屉兼容（现有规范）
- 视觉沿用 Tailwind + shadcn 现有体系；应用宫格用 manifest.icon + title + blurb，不新增设计系统
- 金融等敏感应用入口由 `permissions` + 服务端下发清单共同控制（前端隐藏 ≠ 授权，授权以后端为准）

### 3.5 现有应用迁移映射（零停机）

| 现状 | 迁移动作 | 风险 |
|---|---|---|
| typing 应用 7 页面 | 页面级不动；仅 manifest 声明 category='game' + lifecycle 按需 | 无 |
| social/assistant/lab/settings/admin | 已符合新协议，仅补 category/permissions 声明 | 无 |
| AuthContext | 保留；SSO 上线后仅替换 token 获取实现（见 5.5） | 低 |

---

## 四、后端架构改造：领域分包与解耦

### 4.1 拆分原则（先分包、后拆服务）

1. **领域识别**：按业务能力切（游戏核心 / 对局记录 / 统计分析 / 排行榜 / 模型参数 / 认证 / 用户资料 / 好友 / IM / 词库 / AI / 实验 / 管理）
2. **两步走**：
   - 第一步（服务内）：跨领域的服务（game-core-svc）按领域建二级包 `game / record / stats / leaderboard / model`，包间只允许经 service 接口调用，ArchitectureTest 增加跨领域依赖断言
   - 第二步（拆服务）：仅当某领域出现独立发布节奏/性能隔离需求（如 stats 高频写），按既有 V1 建库模式拆 `stats-svc`——本计划**不预排**，作为触发式决策
3. **一表一写**：实体归属不变（已遵守），拆服务时表随实体走
4. **kernel 瘦身**：按 dead-code 清单清理 11 个零引用类；kernel 新增内容需评审「是否真跨服务」

### 4.2 internal 调用治理

- 建立 `docs/internal-call-map.md`：全量登记 `/api/v1/internal/**` 链路（调用方→被调方→用途→降级策略），改造期间同步维护
- 新增 GatewayRouteConsistencyTest 扩展断言：internal 路径不得出现在网关路由（已有 404 策略，补测试固化）
- 客户端超时/降级统一：各 `*Client` 强制显式超时 + 读降级空结果（现有规范，补代码评审清单项）

### 4.3 服务边界目标（改造后）

| 服务 | 职责收敛 | 变化 |
|---|---|---|
| **auth-svc（新）** | 注册/登录/刷新/吊销/票据（WS ticket 迁入）、后续 OIDC 端点 | 新建，见第五节 |
| user-svc | 用户资料、设置、好友关系 | 认证端点迁出（保留兼容期） |
| game-core-svc | 领域分包：game/record/stats/leaderboard/model | 包结构调整，端口与对外 API 不变 |
| chat-svc / dict-svc / ai-svc / lab-svc | 不变 | 仅配合 auth 迁移改 token 校验来源（无感知，仍走 libs/security） |
| admin-svc | 不变 | internal-call-map 登记 |
| 网关 | 路由 + `/api/v1/workbench/apps` 远程应用清单聚合端点（读 auth-svc 授权 + 静态配置） | 新增 1 条路由 |

---

## 五、单点登录（SSO）系统建设

### 5.1 现状

libs/security 已有：JWT 签发（JJWT 0.12）、网关/服务两级校验过滤器、Redis 令牌吊销；前端 AuthContext 统一 401 → 刷新 → 重登录。**缺**：独立认证服务、标准协议端点、第三方应用票据交换。

### 5.2 方案对比

| 维度 | 方案 A：自建 auth-svc 微服务（推荐） | 方案 B：标准 IdP（Spring Authorization Server / Keycloak） |
|---|---|---|
| 形态 | 新建 Spring Boot 服务（复用 libs/security 全部资产），统一签发 JWT；各服务校验逻辑不变 | 独立部署 OIDC Provider，授权码 + PKCE，签发标准 id_token/access_token |
| 与现有系统兼容 | **无缝**：token 格式、校验过滤器、前端 AuthContext 全部不动，只把签发端点从 user-svc 挪到 auth-svc（网关同路径灰度切流） | 需替换 JWT 校验链为 JWKS 公钥验签、前端改 OIDC 回调流程、Redis 吊销语义重做 |
| 多客户端/第三方接入 | 自定义票据交换（ws-ticket 模式泛化），够用但非标准 | 原生支持 OAuth2 client、scope、consent |
| 运维成本 | +1 个轻服务（Nacos/MySQL/Redis 复用） | +Keycloak 全套（独立 DB、realm 配置、升级运维）或 SAS 定制开发 |
| 团队栈匹配 | 纯现有栈，ArchitectureTest/迁移门禁直接复用 | 引入新概念体系（realm/client/scope），学习成本高 |
| 演进性 | 预留 OIDC 端点（阶段 5 可选补） | 天然标准 |
| 落地周期 | 短（2 周级，见路线图） | 长（1.5~2 倍以上，含迁移） |

**结论：推荐方案 A。** 理由：本项目客户端就是自家前端 + 计划中的第一方远程应用，无第三方生态诉求；libs/security 资产与全程门禁可复用，迁移风险最低；方案 A 的 auth-svc 保留协议升级空间，若未来确需对外生态，再评估切 SAS/Keycloak（token 验签改 JWKS 属局部改动）。

### 5.3 auth-svc 服务边界（方案 A 落地设计）

```
typingGame/auth-svc/                       # 端口 8088，库 typing_game_auth
├── controller/  AuthController(/api/v1/auth/** 兼容现有路径)
│                TicketController(/api/v1/auth/tickets 通用票据，WS/远程应用共用)
│                InternalController(/api/v1/internal/auth/token-info 批量校验/吊销查询)
├── service/     LoginService / RegisterService / TokenService(签发/刷新/吊销)
│                TicketService(一次性短期票据 TTL 30s)
├── repository/  AuthUserRepository(账号凭证表 auth_credential)
│                TokenWhitelistRepository(可选：设备级会话)
├── entity/      AuthCredential(id, user_id NN 唯一, password_hash, status, last_login_at)
├── dto/         LoginRequest/TokenResponse/...
├── config/      SecurityConfig(沿用 libs/security)
└── support/     UserProfileClient(调 user-svc internal 取资料)  # 失败降级：登录仍成功，资料前端兜底
```

- **数据迁移**：`user` 表中凭证字段（密码哈希、状态）剥离 → 新表 `auth_credential`（auth-svc 库）；user_id 保持数值主键不变，user-svc 表不动 —— 迁移脚本提供回滚（数据双写兼容期见 8.2）
- **token 语义不变**：同 claims（userId/roles/exp）、同签名密钥来源，**服务端校验代码零改动**，这是平滑的关键
- 网关：`/api/v1/auth/**` 路由由 user-svc 切至 auth-svc（GatewayRouteConsistencyTest 同步）；compat 期 user-svc 旧端点保留一个迭代后删除

### 5.4 与各系统的集成方式

| 接入方 | 方式 |
|---|---|
| 前端 AuthContext | 仅改登录/刷新请求仍打 `/api/v1/auth/**`（网关已切后端），代码可零改动；后续可选接入 ticket 模式 |
| 业务微服务 | 无感知（JWT 校验不变）；仅 user-svc 删除登录代码 |
| chat-svc WS | `/ws/im?ticket=` 改由 auth-svc TicketService 签发（同 TTL/一次性语义，WsTicketService 代码平移） |
| 远程应用（金融等） | `RemoteAppHost` 先以 ticket 换短期 access token（auth-svc `/tickets/exchange`，aud=应用 id、TTL 10min、scope 受限），iframe 桥内传票；不暴露长期 JWT 给第三方域 |
| admin-svc | 走网关统一校验，不变 |

### 5.5 明确不做（本期）

第三方 OAuth 登录（微信/GitHub）、多租户、remember-device、OAuth2 授权码服务器——记录为 auth-svc 预留演进项。

---

## 六、工作台扩展机制（新应用无缝接入 SOP）

### 6.1 同仓应用接入（以「AI 聊天对话」为例，预计 0.5 周级）

1. `services/aiChat.ts`（唯一 HTTP 层，走 ai-svc 或新 chat 域端点）
2. `features/aichat/`（会话状态、消息流、组件）
3. `workbench/apps/aichat.tsx`：manifest（id='aichat', basePath='/aichat', category='ai', permissions=['profile']）+ routes
4. `registry.ts` 注册 + 启动台自动出现
5. 后端：端点落 ai-svc（`/api/v1/ai/**` 已有），无新服务
6. 门禁：`npm test && npm run build` + registry 护栏测试

### 6.2 远程应用接入（以「金融应用」为例）

**前置门槛（安全）**：独立部署、独立域名/端口、独立数据库（finance 域一库一服务）、HTTPS；接入审批 = 服务端远程清单配置 + permissions 授权，**无前端配置即不出现入口**。

流程：
1. 应用方按「票据交换协议」实现：`POST /tickets/exchange`（ticket→短 token）+ postMessage 握手协议（握手/上下文/路由/登出四类消息，协议文档随本计划冻结）
2. 平台侧：网关加远程应用路由规则（路径白名单）、`registry.remote.ts` 配置清单（id/entryUrl/allowedOrigins/permissions）、`RemoteAppHost` 通用宿主（已由 3.3 提供，应用零平台代码）
3. 数据边界：金融后端自成 `finance-svc`（如未来自研）或完全独立系统仅经 iframe 接入；平台不碰其数据，仅传身份
4. CSP/沙箱：iframe `sandbox="allow-scripts allow-same-origin allow-forms"` 精确枚举 + Origin 白名单校验（沿用 chat-svc WS 握手 Origin 校验模式）

### 6.3 扩展机制护栏

- registry 护栏测试（basePath/权限枚举）
- 远程清单需 code review + 部署配置双确认
- `docs/app-integration-guide.md` 作为 SOP 落库，与 rules 同步维护

---

## 七、分阶段实施路线图

> 时间为单人全职投入的估算区间（可按人力折算），每阶段结束有可验证交付与回滚点；阶段间仅强依赖标注处串行，其余可并行。

### Phase 0：基线与卫生（第 1 周）
| 任务 | 边界 | 验证 |
|---|---|---|
| 死代码清理（11 个后端零引用类 + 前端 3 项，按 dead-code-scan 清单） | 只删零引用文件 | `mvn -o test` + `npm run build` 全绿 |
| RocketMQ 接入选型 PoC（统计落库异步化候选链路 1 条）/ 或明确延期 | 不改主流程 | smoke.ps1 |
| internal-call-map 文档初版 | 只读登记 | 评审 |

**交付物**：干净基线 + 调用图谱。**依赖**：无。

**执行记录（2026-12-01）**：
- 死代码清理：已完成（14 个零引用文件删除，前后端门禁全绿）
- RocketMQ PoC：**明确延期**。复核发现 docker-compose 实际未定义 RocketMQ/Zipkin（仅 nacos/redis/mysql + 8 应用服务），pom 与配置均无 MQ 依赖——「已部署」前提不成立；且统计落库旁路调用（user-svc 回写、dict-svc 词统计）已具备同步降级，IM 实时事件已由 Redis Pub/Sub 覆盖，无事件解耦紧迫缺口。接入需先补基础设施定义与依赖，超出 Phase 0「基线卫生、不改主流程」边界，移入后续触发式决策（与 stats-svc 拆分同类评估）。README 中「RocketMQ/Zipkin 已启动」的过期描述留待 Phase 5 文档同步修正
- internal-call-map：见 `typingGame/docs/internal-call-map.md`

### Phase 1：前端工作台框架 Phase-1（第 2-4 周）
| 任务 | 边界 | 验证 |
|---|---|---|
| manifest 协议扩展（category/permissions/lifecycle）+ registry 护栏测试 | 协议冻结为本阶段第一任务 | registry.test |
| Shell：启动台 /apps + 账户菜单 + 通知中心（IM 事件接入） | 不改各应用内部 UI | 浏览器联调 + npm test |
| useAppLifecycle + wbBus（默认无钩子，现有应用零改动） | 事件总线仅新增消费方使用 | 单测 |
| 现有 6 应用 manifest 补声明 + typing 应用归类 | 页面不动 | build |
| `docs/app-integration-guide.md` SOP | 文档 | — |

**交付物**：启动台形态的新工作台，老用户路由全部兼容（LegacyRedirect 保留）。**依赖**：无（可与 Phase 0 并行）。

### Phase 2：auth-svc 与 SSO（第 5-6 周，依赖 Phase 0）
| 任务 | 边界 | 验证 |
|---|---|---|
| auth-svc 骨架 + V1 迁移（auth_credential）+ 凭证数据迁移脚本（含回滚） | user-svc 表不动 | verify-migrations |
| 登录/注册/刷新/吊销/WS-ticket 迁移；网关 `/api/v1/auth/**` 切流 | token 语义不变，服务端校验零改动 | smoke + 主流程回归（登录/IM/游戏） |
| user-svc 认证代码删除 + compat 端点下线 | 兼容期 1 个迭代 | mvn test |
| 票据交换端点 `/tickets/exchange`（为远程应用预留） | 协议文档冻结 | 单测 |

**交付物**：独立认证中心，登录体验不变。**回滚点**：网关路由切回 user-svc。

### Phase 3：后端领域分包与治理（第 7-9 周，依赖 Phase 0；可与 Phase 2 并行）
| 任务 | 边界 | 验证 |
|---|---|---|
| game-core-svc 四领域分包（game/record/stats/leaderboard/model） | 对外 API、端口、路由全部不变 | ArchitectureTest 新增跨领域断言 + 全量 mvn test |
| kernel 瘦身评审机制 + 新增内容门禁 | 规范入 backend-structure-spec | 评审记录 |
| internal 链路超时/降级补齐（按 call-map 逐条） | 不改业务语义 | smoke |
| `/api/v1/workbench/apps` 网关聚合端点（远程清单 + 授权） | 读接口，读失败降级空 | 单测 |

**交付物**：包边界护栏 + 调用治理完成；**不做**：不新增拆分服务（stats-svc 触发式）。

### Phase 4：远程应用接入机制 + 首个扩展应用（第 10-12 周，依赖 Phase 1 + Phase 2 的 exchange 端点）
| 任务 | 边界 | 验证 |
|---|---|---|
| RemoteAppHost（iframe 桥：握手/上下文/路由/登出）+ sandbox/Origin 白名单 | 协议冻结 | 单测 + 演示应用联调 |
| AI 聊天对话应用（同仓 SOP 接入，独立会话域） | 复用 ai-svc，会话存储落 chat-svc 或新表（评审定） | 主流程回归 |
| 金融应用接入 Demo（可用独立小应用模拟：登录票据交换 + 用户上下文展示） | 仅接入协议验证，不含真实金融业务 | 演示环境 |

**交付物**：异构应用可插拔验证通过。**回滚点**：远程清单配置删除即下线。

**执行结果（2026-12-01）**：4-A（RemoteAppHost + remoteBridge 协议层 + registry.remote + 票据服务封装）、4-B（AI 聊天应用：ai-svc 会话/消息分页接口 + aichat 前端应用）、4-C（接入指南桥协议文档）已完成。**金融应用 Demo 取消**（需求方确认属口误）：远程应用机制以 `RemoteAppHost` 通用宿主 + `remoteBridge.test.ts`/`registry.remote.test.ts` 单测 + `apps.remote.local.ts` 本地 fixture 验证，不再交付演示应用。

### Phase 5：收尾与加固（第 13 周）
文档同步（README/spec/rules/GatewayRouteConsistencyTest）、全量回归、灰度观察、Phase 3 遗留触发式决策评审（是否拆 stats-svc、是否补 OIDC）。

**执行结果（2026-12-01）**：

- 文档同步：根 README / typingGame README / app-64 README / `docs/backend-architecture.md` 删除 Zipkin、RocketMQ 过期描述（Compose 已在 P4 移除且代码未接入）；README 补「存量凭证迁移」步骤（`deploy/migrations/001/002`）；`.trae/rules/project-rules.md` 服务清单补 `auth-svc` 并修正 user-svc 职责。
- 加固：父 POM 的 maven-compiler-plugin 补 `<parameters>true</parameters>`——项目未继承 `spring-boot-starter-parent`，全仓 70 处省略名称的 `@PathVariable/@RequestParam` 在此前属运行时隐患。
- 遗留决策（不阻塞）：是否拆 stats-svc、是否补 OIDC、是否引入消息队列/链路追踪，按「出现真实瓶颈再决策」处理。

### 里程碑汇总

```
W1  ── 基线（Phase 0）
W2-4 ── 工作台框架（Phase 1）────────┐
W5-6 ── SSO/auth-svc（Phase 2）──────┼──→ W10-12 远程接入机制+AI聊天（Phase 4）
W7-9 ── 后端分包治理（Phase 3）──────┘         │
                                    W13 ── 收尾加固（Phase 5）
```

---

## 八、风险评估与应对

| # | 风险 | 场景 | 应对 |
|---|---|---|---|
| R1 | 登录迁移中断服务 | auth-svc 切流时凭证数据不一致 | 迁移脚本幂等 + 兼容期双端点保留（网关秒级切回）；切流前 `deploy/smoke.ps1` + 登录/IM/游戏主流程手工回归清单 |
| R2 | 凭证数据迁移丢失/回滚困难 | password_hash 搬运 | 新旧表并存一个迭代（写双读旧→验证→切读→删旧），回滚 SQL 随迁移脚本交付；迁移前后 count/checksum 校验 |
| R3 | 前端路由兼容破坏书签/外链 | basePath 调整、启动台替代顶栏 | 路由只增不改；LegacyRedirect 保留全部旧路径映射；发版前全路由快照测试（buildRoutes 断言） |
| R4 | iframe 远程应用安全（token 泄露、点击劫持） | 金融应用桥接 | 短期票据（10min/aud 绑定）不传长期 JWT、Origin 白名单、CSP frame-ancestors、sandbox 精确枚举、敏感操作由远端服务端二次鉴权 |
| R5 | 服务分包引入跨领域回归 | game-core 包结构调整触碰统计/排行 | 纯包移动不改逻辑（PR 只做 move+import），ArchitectureTest 跨领域断言先行（先红后绿），全量 `mvn -o test` |
| R6 | 事件总线滥用导致应用耦合 | wbBus 变全局状态仓 | 规范限定「通知类事件」用途、页面卸载清理、评审清单项；跨应用数据一律 services 拉取 |
| R7 | IM/游戏实时链路受 auth 迁移影响 | ws-ticket 签发方变更 | ticket 语义（TTL/一次性/键格式）不变，ImRealtimeTest 回归；chat-svc 校验逻辑不动 |
| R8 | 并行阶段互相踩踏 | Phase 1/2/3 同仓并行 | 阶段分支命名 `phase1-workbench` / `phase2-auth` / `phase3-domain`，改动目录天然隔离（workbench|auth-svc|game-core 包）；合入顺序 0→1→2→3 |
| R9 | 时间估算失真 | 人力波动 | 每阶段按「可独立交付」切分，中断时已交付阶段不受影响；Phase 4 可整体后移不阻塞 1-3 |

### 8.2 兼容性承诺（贯穿）

- 对外 REST 路径除 `/api/v1/auth/**` 后端归属外**全部不变**；token 格式不变；数据库用户表结构不变
- 每阶段合入 master 前门禁：`mvn -o test`（11 模块）+ `npm test && npm run build` + 涉迁移跑 verify-migrations + 涉启动跑 smoke

---

## 九、验收标准（整体改造完成定义）

1. 启动台可见 6+2 应用（含 AI 聊天、金融 Demo），旧路由全部可达（快照测试通过）
2. 登录/刷新/吊销由 auth-svc 提供，user-svc 无认证代码；SMOKE 全绿
3. game-core-svc 跨领域依赖断言在 ArchitectureTest 中生效
4. 远程应用经票据交换 + iframe 桥接入演示通过，清单删除即下线
5. internal-call-map 与 app-integration-guide 落库并评审通过
6. 全程线上零停机（改造窗口内现有功能可用性不下降）

---

## 附：与现有规范的衔接

- 本计划不修改 `.trae/rules/project-rules.md` 既有约束，新增约定（wbBus 用途边界、kernel 增量门禁、远程应用安全基线）经评审后增补进 rules 对应章节
- 数据库一律走 Flyway + verify-migrations 门禁；新服务（auth-svc）按 V1 建库模式
- git：每 Phase 独立分支，中文提交信息，master 合并前门禁通过
