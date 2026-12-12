# 安全基线

> 状态：现状（2026-12-11）
> 适用：`typingGame` 全部微服务、网关、部署脚本与前端构建。
> 定位：生产上线前的最低安全清单；不是完整安全设计文档。

---

## 1. 当前已具备的控制

| 控制 | 实现位置 | 说明 |
|------|----------|------|
| 密钥外置 | `application-dev.yml` | 数据库、Redis、JWT 均使用 `${ENV}` 且无默认值，缺失即启动失败（fail-fast） |
| 认证 | `libs/security`、`auth-svc` | 无状态 JWT，签发/刷新/吊销独立在 `auth-svc`；`user-svc` 不再处理密码 |
| 账号注销 | `auth-svc` `AccountDeletionServiceImpl` | 重验密码 + 用户名确认后编排各服务幂等清理，最后删除凭证；按 userId 在 Redis 写入失效标记，旧 access/refresh token 立即 401 |
| 网关边界 | `api-gateway` | 任何包含 `/internal/` 的路径一律 404；服务间调用只走 `/api/v1/internal/**` |
| 限流 | `GatewayGuardFilter` / `RateLimiter`（内存或 Redis） | IP 与用户双维度固定窗口；默认内存实现，`GATEWAY_RATE_LIMIT_BACKEND=redis` 时多实例共享限额，Redis 故障放行，超限 429 |
| 后台鉴权 | `libs/security` | `/api/v1/admin/**` 与 `/api/v1/internal/admin/**` 需要管理员身份 |
| 操作审计 | `admin-svc` `OperationLogService` | 后台写操作记录操作人、方法、路径、查询、请求体、状态、IP、耗时；密码/令牌等字段落库前打码 |
| 密码存储 | `auth-svc` | BCrypt 哈希，明文不落库、不写日志 |
| 双因素认证 | `auth-svc` `MfaServiceImpl` / `TotpService` | TOTP（30 秒、SHA-1、6 位，±1 窗口）；密钥 AES-GCM 密文落库，8 个一次性恢复码仅存 BCrypt 哈希；同一时间步拒绝重放；默认全员可选，角色可由 `AUTH_MFA_REQUIRED_ROLES` 强制 |
| 数据库隔离 | `typingGame/DB/00-create-schemas.sql` | 每服务独占 schema，迁移由所属服务 Flyway 管理 |

### 1.1 后台角色与三分域

| 角色 | 可访问分区 | 能力边界 |
|------|------------|----------|
| `admin` 超级管理员 | 平台 / 内容 / 数据 | 全部后台接口；唯一可分配角色的角色 |
| `platform_admin` 平台管理员 | 平台管理 | 用户资料与状态、系统参数、高级配置、操作日志、实验室、开放 API Key 查看（签发/吊销仅超级管理员） |
| `content_admin` 内容运营 | 内容运营 | 系统词库、系统公告、怪物配置、游戏规则 |
| `data_admin` 数据分析 | 数据分析 | 概览、对局记录、趋势、字符统计、排行与聊天/AI 数据查看，**默认只读** |
| `support` 客服 | 平台管理（只读） | 仅用户列表与用户资料查询；不可改状态、角色、配置或删除数据 |
| `content_reviewer` 内容审核 | 内容运营（只读） | 系统词库、公告、怪物配置、规则查看；不可新建、修改、发布或删除 |
| `user` 普通用户 | 无 | 不可进入后台 |

**落地方式**：
1. 角色白名单在 `JwtTokenProvider`，未知角色值降级为 `user`。
2. `JwtAuthenticationFilter` 保留精确角色（`ROLE_PLATFORM_ADMIN`、`ROLE_SUPPORT` 等），所有后台角色同时补 `ROLE_ADMIN`，以兼容下游 `/api/v1/internal/admin/**` 的粗粒度校验；网关对含 `/internal/` 的路径一律 404，细粒度校验集中在 admin-svc。
3. 权限模型：`AdminPermission` 定义「资源 + 读写」权限点，`AdminRolePermissions` 维护角色 → 权限点，`AdminDomainPolicy` + `AdminDomainInterceptor` 维护路径 → 权限点并拦截跨区请求；数据域只读，未登记路径按平台配置权限兜底，新增接口必须显式登记。
4. 角色分配（`PATCH /users/{id}/role`）与开放 API Key 签发/吊销继续仅限超级管理员，不通过权限点授予，避免提权入口扩散。
5. 前端导航与只读态按同一套权限点映射过滤（`app-64/src/features/admin/adminDomains.ts`），但仅改善体验；服务端始终二次校验。

### 1.2 开放读 API Key

- 归属：`typing_game_auth.api_key` 由 auth-svc 独占写入；密钥格式 `kd_` + 32 字节安全随机数，库中只存 SHA-256 哈希与前 10 字符前缀，明文只在创建响应出现一次。
- 权限：管理端走 admin-svc 代理（`/api/v1/admin/api-keys`），平台域可查看，**签发/吊销仅超级管理员**（`AdminDomainPolicy.requiresSuperAdmin`）。
- 校验：网关 `OpenApiKeyFilter` 先按密钥 SHA-256 摘要做固定窗口限流（默认 20 次/秒，`OPEN_API_PER_SECOND`），再实时调用 auth-svc `POST /api/v1/internal/api-keys/validate`（无缓存，吊销立即生效），按路径校验 scope；通过后**删除 `X-API-Key` 头**再转发。限流命中的请求不调用 auth-svc，也不消耗每日配额。
- 配额：`api_key.daily_quota`（0=不限）由 auth-svc 用 Redis Lua 原子「先判断后自增」，按 Asia/Shanghai 自然日计数；超限返回 429 且不刷新 `last_used_at`，避免超限请求稀释用量。
- 失败策略：缺/无效/过期/吊销 → 401，scope 不足 → 403，未登记开放路径 → 404，频率超限/配额用尽 → 429，auth-svc 不可达/超时 → 503（fail-closed，绝不放行）。限流与配额使用的 Redis 故障时放行并告警（fail-open），不影响鉴权结论。
- 暴露面：开放端点只读、分页/条数有上限（排行榜 limit 1–100），并有按密钥频率与每日配额双重约束；内部校验接口位于 `/api/v1/internal/**`，网关对外统一 404。

### 1.3 双因素认证（MFA）

- 绑定：`POST /api/v1/auth/mfa/setup` 生成 Base32 TOTP 密钥（未启用），`POST /api/v1/auth/mfa/enable` 校验 6 位验证码后启用并返回 8 个一次性恢复码；重复绑定必须先停用，避免无二次确认换绑。
- 登录：密码通过后若已启用 MFA，`/auth/login` 只返回 5 分钟有效的 `mfa_challenge` 令牌；`/auth/mfa/login` 校验 TOTP 或恢复码后才签发正式双 token，挑战令牌成功后立即吊销。挑战令牌不是 access token，业务服务过滤器天然拒绝。
- 存储：TOTP 密钥使用 AES-256-GCM 加密（`AUTH_MFA_ENCRYPTION_KEY`，未配置时由 `JWT_SECRET` 派生，仅限本地）；恢复码只存 BCrypt 哈希，使用一次即删除；`mfa_last_used_step` 拒绝同一步进验证码重放。
- 强制：`AUTH_MFA_REQUIRED_ROLES` 命中的角色未绑定时，令牌写入 `mfaEnrollmentRequired`，过滤器只放行 MFA 绑定、改密、登出、`/auth/me`、刷新与 actuator；绑定成功后需重新登录换发令牌。
- 失败策略：验证码错误与密码错误共享登录失败计数与锁定（默认 5 次/15 分钟），不区分具体失败原因。
- 审计：启用/停用写入 `user_audit_event`（`MFA_ENABLE` / `MFA_DISABLE`），由 admin-svc 聚合查询。
- 密钥轮换：更换 `AUTH_MFA_ENCRYPTION_KEY` 会使历史密钥不可解密，用户需用恢复码停用后重新绑定；该操作必须与恢复码可用性一并评估。

### 1.4 AI 内容安全

- 输入侧：超过 `ai.safety.max-input-chars`（默认 4000）或命中 `ai.safety.blocked-words` 时直接拒绝，不写库、不扣配额、不调用供应商。
- 输出侧：命中违禁词替换为 `ai.safety.mask`（默认 `***`）后再落库与返回；日志只记录命中事实与 `userId/conversationId`，**不记录原文**。
- 配置：违禁词通过环境变量 `AI_SAFETY_BLOCKED_WORDS` 注入（逗号分隔），`AI_SAFETY_ENABLED=false` 仅用于排障。关键词过滤是兜底；外部审核适配已内置（`AI_MODERATION_ENABLED=true` + `AI_MODERATION_URL`，契约 `POST {text}` → `{allowed, reason}`），本地过滤通过后才调用，审核超时/5xx/空响应默认按拒绝处理（`AI_MODERATION_FAIL_OPEN=false`）。

---

## 2. 配置与密钥矩阵

| 配置项 | `local`（默认开发） | `dev` / 生产 | 要求 |
|--------|--------------------|--------------|------|
| `MYSQL_USER` / `MYSQL_PASSWORD` | `root` / `123456` | 必须由环境变量注入 | 生产禁止复用 local 默认值 |
| `REDIS_PASSWORD` | `123456` | 必须由环境变量注入 | 生产启用密码与网络隔离 |
| `JWT_SECRET` | 仓库内置开发密钥 | 必须由环境变量注入 | 生产必须重新生成，不得使用仓库值 |
| `AUTH_MFA_ENCRYPTION_KEY` | 未配置（由 `JWT_SECRET` 派生） | 必须由环境变量注入 | Base64 的 16/24/32 字节；生产禁止依赖派生，轮换会让已绑定用户需用恢复码重绑 |
| `AUTH_MFA_REQUIRED_ROLES` | 空（全员可选） | 建议至少 `admin,platform_admin` | 逗号分隔角色名；设为空可暂时关闭强制 |
| `NACOS` 账号 | 无 | 按部署环境配置 | 生产开启鉴权 |

**规则**：
1. `local` profile 只用于本机开发，禁止在共享/生产环境启用。
2. 生产部署必须显式设置 `SPRING_PROFILES_ACTIVE=dev` 并提供全部环境变量。
3. 轮换 `JWT_SECRET` 会让已签发令牌立即失效，属于预期行为，需在维护窗口执行。

---

## 3. 默认账号

`user-svc` 的 `V1__init.sql` 会种子化两个本地账号：

| 账号 | 初始密码 | 角色 | 用途 |
|------|----------|------|------|
| `admin` | `admin123` | `admin` | 本地管理后台联调 |
| `test` | `test123` | `user` | 本地普通用户联调 |

**上线前必须**：
1. 修改两个账号密码，或删除 `test` 账号。
2. 禁止在生产库执行带种子账号的初始化脚本（生产应使用空 schema + 受控建号流程）。
3. 管理端首次登录后立即修改密码。系统已实现「首次登录强制改密」：`auth_credential.must_change_password` 标记默认口令账号，登录/刷新时写入 JWT 声明，安全过滤器对除改密、登出、`/auth/me`、刷新与 actuator 外的请求统一返回 403，改密成功后清零并要求重新登录。IM WebSocket 的 `?token=` 回退绕过 Servlet 过滤器，握手拦截器同样拒绝带标记的令牌（403），一次性票据入口本身已被过滤器拦截。
4. 管理账号必须启用 MFA，并保存恢复码；建议生产 `AUTH_MFA_REQUIRED_ROLES=admin,platform_admin` 强制约束。

---

## 4. 敏感操作审计

- 覆盖范围：`admin-svc` 代理的**所有非 GET** 后台请求（新增、修改、删除、启停等）。
- 记录内容：`operatorId`、HTTP 方法、路径、查询串、请求体（≤2000 字符）、响应状态、成功标记、IP、耗时。
- 脱敏字段：`password`、`passwd`、`oldPassword`、`newPassword`、`confirmPassword`、`token`、`accessToken`、`refreshToken`、`secret`、`authorization`、`credential`；查询串中的同名参数同样打码。API Key 签发请求体中的 `plainKey` 仅存在于响应，不在请求体，无需额外脱敏。
- 失败策略：审计落库失败只记录 WARN，不阻断业务。
- 查询入口：`GET /api/v1/admin/operation-logs`（管理员）。

**后续**：审计日志保留期与归档策略、按操作人/路径的告警规则（阶段 C）。

---

## 5. 上线前检查清单

- [ ] `SPRING_PROFILES_ACTIVE=dev`，`MYSQL_PASSWORD`、`REDIS_PASSWORD`、`JWT_SECRET`、`AUTH_MFA_ENCRYPTION_KEY` 均已注入且非仓库默认值。
- [ ] `admin` / `test` 默认密码已修改或账号已删除；首次登录强制改密已生效（默认口令账号业务请求返回 403）。
- [ ] 管理账号已绑定 MFA 并离线保存恢复码；`AUTH_MFA_REQUIRED_ROLES` 已按运营要求设置。
- [ ] 已验证启用 MFA 的账号登录出现二次验证、错误验证码计入锁定、恢复码只能使用一次。
- [ ] 网关外网只暴露 8080；8081–8089 不对公网开放。
- [ ] `/api/v1/internal/**` 经网关访问返回 404（`deploy/smoke.ps1` 已断言）。
- [ ] 管理端账号为最小必要集合，离职/交接后及时回收。
- [ ] 审计日志可查询，敏感字段已打码（抽查一次用户新增/改密请求与一次 API Key 签发）。
- [ ] HTTPS 由入口层（Nginx/SLB）终止，内网服务不直接暴露。
- [ ] 数据库与 Redis 仅内网可达，备份加密存储。
- [ ] 依赖漏洞扫描（`pnpm audit`、Maven 依赖检查）无高危未处理项。

---

## 6. 已知差距（按优先级）

| 差距 | 风险 | 计划 |
|------|------|------|
| `local` profile 内置默认口令与 JWT 密钥 | 误用 local 上线将直接暴露 | 部署文档强调 + CI 检查生产 profile；中期拆分 `local` 专用密钥文件 |
| ~~无 MFA~~ | 已修复：TOTP 绑定/启用/停用、登录二次校验、一次性恢复码、管理员可强制 | `V5__mfa.sql`、`MfaServiceImpl`、`LoginServiceImpl`、`JwtAuthenticationFilter` |
| ~~无首次登录强制改密~~ | 已修复：`auth_credential.must_change_password` + JWT 声明 + 过滤器拦截；迁移脚本只标记已知默认口令哈希 | `V3__force_password_change.sql`、`JwtAuthenticationFilter` |
| ~~无账号注销/数据删除~~ | 已修复：`DELETE /api/v1/auth/account` + 各服务内部幂等删除；聊天消息匿名化、审计日志脱敏、userId 级令牌失效 | `AccountDeletionServiceImpl`、`AccountDeletionRemoteClient` |
| JWT 为对称共享密钥 | 任一服务泄露即可伪造 | 阶段 C 评估非对称签名 + 密钥轮换 |
| 无登录失败锁定/验证码 | 暴力破解 | 阶段 B 增加登录限流与失败计数 |
| 无权限点编辑/授权审计界面 | 权限调整需改代码发布，运营无法自助 | 权限点模型已落地；待运营需要动态授权时再建界面，避免提前抽象 |
| 审计日志无保留期与告警 | 追溯与合规不足 | 阶段 C 增加归档任务与异常操作告警 |
| 无统一依赖漏洞扫描门禁 | 供应链风险 | 阶段 B 纳入 CI |

---

## 7. 验证命令

```powershell
# 1) 确认 internal 接口经网关不可见（需栈已启动）
pwsh ./typingGame/deploy/smoke.ps1

# 2) 确认生产 profile 缺失环境变量时启动失败（不应带默认值启动）
$env:SPRING_PROFILES_ACTIVE='dev'
# 不设置 MYSQL_PASSWORD / JWT_SECRET，启动应报缺少配置

# 3) 后台审计脱敏单测
cd typingGame
mvn -o -pl admin-svc -am test

# 4) MFA 算法、领域服务与过滤器契约
mvn -o -pl auth-svc -am test

# 5) 后台权限点、角色映射与角色分配校验
mvn -o -pl admin-svc,user-svc,libs/security -am test
```

---

## 8. 关联代码

- `typingGame/libs/security/`：JWT 签发校验、认证过滤器、令牌吊销
- `typingGame/auth-svc/`：登录凭证、刷新、吊销
- `typingGame/api-gateway/`：路由、`/internal/` 拦截、限流
- `typingGame/admin-svc/.../service/OperationLogService.java`：审计与脱敏
- `typingGame/admin-svc/.../support/security/AdminDomainPolicy.java`：后台三分域路径映射与角色准入
- `typingGame/libs/security/.../JwtTokenProvider.java` / `JwtAuthenticationFilter.java`：角色白名单与 authorities
- `typingGame/*/src/main/resources/application-local.yml` / `application-dev.yml`：配置矩阵
