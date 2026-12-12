# 跨服务 internal 调用图谱（internal-call-map）

> 版本：v1.3（2026-12-11；v1.3 登记用户侧敏感操作审计 auth/game-core → admin 链路；v1.2 登记 Phase 3.3 逐条核对结论：13 条 HTTP 链路超时/降级策略与代码一致、无缺口）
> 目的：全量登记 `/api/v1/internal/**` 跨服务调用链路（调用方 → 被调方 → 用途 → 超时 → 降级策略），为服务拆分、认证迁移（auth-svc）、领域分包提供改造基线视图，防止迁移漏改。
> 维护约定：**任何新增/修改/删除 internal 链路的改动，必须同步更新本表**；本表与代码不一致时以代码为准并立即修表。

## 一、调用链总表（按调用方分组）

### admin-svc（RestTemplate `adminRestTemplate`，connect 2s / read 3s，见 `config/AdminClientConfig.java`）

| Client | 目标服务 | 目标路径 | 用途 | 降级策略 |
|---|---|---|---|---|
| `AdminOverviewClient` | user / game-core / chat / dict（section→service 映射硬编码于 `AdminLocalController`） | `/api/v1/internal/admin/overview/{section}` | 管理端数据概览汇总 | 单段失败 `log.warn` + return null，整页不中断（`fetchSection`） |
| `AdminProxyClient` | user / game-core / chat / dict / ai / lab（`AdminRoutes.resolveTargetService` 路由） | `/api/v1/internal/admin/**`（透传前端 `/api/v1/admin/**`） | 管理端 HTTP 通配代理 | `HttpStatusCodeException` 原样回传下游状态码与响应体；**连接类异常无降级**（500 兜底） |

### auth-svc（RestTemplate `authRestTemplate`，connect 2s / read 3s，见 `config/AuthClientConfig.java`，Phase 2.2 新增）

| Client | 目标服务 | 目标路径 | 用途 | 降级策略 |
|---|---|---|---|---|
| `UserProfileClient` | user-svc | `/api/v1/internal/users/username/{username}`、`/{userId}`（读）、`POST /`（建号）、`DELETE /{userId}`（补偿）、`/{userId}/last-login`（写） | 登录存在性查证、注册建号与补偿删除、资料 enrich、最后登录时间回写 | 读：404→null；非 404 → 转 500 fail-closed（登录/refresh 的存在性查证失败必须中断，防止误建号）；资料 enrich 失败可降级（仅 userId/role）；`deleteUser`/`touchLastLogin` 补偿类失败仅 `log.warn`，不影响主响应 |
| `UserAuditClient` | admin-svc | `/api/v1/internal/audit/events`（POST） | 改密、账号注销成功后写入统一审计（`method=AUDIT`）；改密在事务提交后上报 | 异常 → `log.warn` + false，审计属旁路，不影响认证/注销结果 |

### ai-svc（RestTemplate，connect 2s / read 3s，见 `config/RestTemplateConfig.java`）

| Client | 目标服务 | 目标路径 | 用途 | 降级策略 |
|---|---|---|---|---|
| `GameCoreClient` | game-core-svc | `/api/v1/internal/player-data/game-records`、`/weak-chars` | 取对局记录与弱字符供 AI 建议 | `RestClientException` → `log.warn` + 空列表 |
| `UserProfileClient` | user-svc | `/api/v1/internal/users/{userId}` | 查用户公开档案 | 404→null；其他异常 → `log.warn` + null |
| `LlmWorkflowClient` | （第三方 LLM/Coze，非集群链路，一并登记） | 配置项 `ai.llm.url` | LLM/工作流调用 | 超时单独配置 connect 3s / read 15s；异常转中文降级文案，不抛业务层 |

### chat-svc（RestTemplate `chatRestTemplate`，connect 2s / read 3s，见 `config/ChatClientConfig.java`）

| Client | 目标服务 | 目标路径 | 用途 | 降级策略 |
|---|---|---|---|---|
| `UserProfileClient` | user-svc | `/api/v1/internal/users/{userId}`、`/batch`、`/ids`、`/{userId}/exists` | 单个/批量档案、全量 ID、存在性 | 404→null；其他异常 → `log.warn` + null / 空 Map / 空 List / false（各方法独立 catch） |
| `UserSvcFriendsClient` | user-svc | `/api/v1/internal/friends/ids?userId=` | 取好友 ID 列表 | 异常 → `log.warn` + 空列表（按无好友） |
| `UserSvcCanMessageAdapter` | user-svc | `/api/v1/internal/friends/can-message` | 发消息前好友鉴权 | **Client 无降级**；调用方 `CanMessageGuard` catch 后 return false（按非好友拒绝，fail-closed，安全优先） |

### game-core-svc（RestTemplate `gameRestTemplate`，connect 2s / read 3s，见 `config/RestTemplateConfig.java`）

| Client | 目标服务 | 目标路径 | 用途 | 降级策略 |
|---|---|---|---|---|
| `UserProfileClient` | user-svc | `/api/v1/internal/users/{userId}`（读）、`/{userId}/game-summary`、`/{userId}/daily-stats`（写） | 读档案 / 结算回写一局汇总与日统计 | 读：404→null、异常→warn+null；写：异常→仅 `log.warn` 吞掉，不影响对局入库 |
| `HttpWordSource` | dict-svc | `/api/v1/internal/dictionaries/ids`、`/words` | 取可用词库 ID 与词条（实现 `WordSource` 端口） | 异常 → `log.warn` + 空列表（按空词库） |
| `DictionaryPracticeClient` | dict-svc | `/api/v1/internal/dictionaries/practice` | 结算后回写词条练习/错误次数 | 异常 → `log.warn` + return 0，结算继续 |
| `UserAuditClient` | admin-svc | `/api/v1/internal/audit/events`（POST） | 个人数据导出成功后写入统一审计（`method=AUDIT`） | 异常 → `log.warn` + false，不阻断下载响应 |

### user-svc（RestTemplate `userRestTemplate`，connect 2s / read 3s，见 `config/UserClientConfig.java`）

| Client | 目标服务 | 目标路径 | 用途 | 降级策略 |
|---|---|---|---|---|
| `GameCoreBootstrapClient` | game-core-svc | `/api/v1/internal/bootstrap-user/{userId}` | 新用户注册后初始化对局侧配置 | 异常 → `log.error`（完整堆栈），**不回滚**已写入账号 |
| `NotificationClient` | chat-svc | `/api/v1/internal/notifications` | 好友申请等业务事件写入统一通知中心 | 异常 → 仅 `log.warn` + false，通知属旁路，不影响好友关系落库 |

## 二、被调端点反向索引（internal 端点 ↔ 调用方）

| 被调 Controller | 基路径 | 端点 | 调用方 |
|---|---|---|---|
| user-svc `InternalUserController` | `/internal/users` | {userId}、batch、ids、{userId}/exists、{userId}/game-summary、{userId}/daily-stats、username/{username}（Phase 2.2）、POST 创建（Phase 2.2）、DELETE {userId}（Phase 2.2）、{userId}/last-login（Phase 2.2） | ai / chat / game-core 三方（存量 6 端点）；auth（Phase 2.2 新增 4 端点） |
| user-svc `InternalFriendController` | `/internal/friends` | can-message、ids | chat |
| 各服务 `InternalAdminController`（user/game-core/chat/dict/ai）+ dict `DictionaryAdminController` + game-core `GameRuleAdminController`（`/internal/admin/game-rules`）+ lab `LabAdminController` | `/internal/admin/**` | 分页列表 / PATCH / DELETE / overview 等 50+ 端点 | admin-svc `AdminProxyClient` 通配代理（前端经 `/api/v1/admin/**` 间接使用） |
| game-core `InternalPlayerDataController` | `/internal/player-data` | game-records、weak-chars | ai `GameCoreClient` |
| game-core `InternalBootstrapController` | `/internal` | bootstrap-user/{userId} | user `GameCoreBootstrapClient` |
| dict `InternalDictionaryController` | `/internal/dictionaries` | ids、words、practice | game-core `HttpWordSource` + `DictionaryPracticeClient` |
| chat `InternalNotificationController` | `/internal/notifications` | POST 发布 | user `NotificationClient`（好友申请；后续游戏/任务事件复用） |
| admin `InternalAuditController` | `/internal/audit` | POST events | auth `UserAuditClient`（改密/注销）、game-core `UserAuditClient`（导出） |

**孤儿端点核对结论（v1.0）**：无无人调用的 internal 端点；ai-svc、lab-svc 无 `/overview/*` 端点且未被调用，无悬空。

## 三、网关屏蔽策略（边界守护）

- 文件：`api-gateway/src/main/java/com/typinggame/gateway/GatewayGuardFilter.java`
- 行为：路径含 `/internal/` 一律返回 404，不进路由链；`GlobalFilter` + `Ordered.HIGHEST_PRECEDENCE`，先于限流/鉴权执行
- 固化测试：`GatewayRouteConsistencyTest`（internal 路径不得出现在网关路由）

## 四、降级模式约定（评审基线）

1. **读旁路统一空值降级**：null / 空集合 / false + `log.warn`，主流程不因旁路读失败中断
2. **例外一（fail-closed）**：好友鉴权 `can-message` 失败按拒绝处理（安全优先于可用性）
3. **例外二（透传）**：`AdminProxyClient` 保留下游状态码原样回传；连接类异常无降级，以 500 兜底
4. **写旁路仅告警**：结算回写类（game-summary / daily-stats / practice）失败只 `log.warn`，不得回滚主库事务
5. **超时基线**：集群内统一 connect 2s / read 3s；外呼 LLM 单独放宽（3s / 15s，可配置）

## 五、非 HTTP 的服务间协作（登记备查）

| 机制 | 位置 | 说明 |
|---|---|---|
| WS 票据 | chat-svc `WsTicketService` + `ImHandshakeInterceptor` | 消费侧：WS 握手 `?ticket=`，Redis `im:ticket:<uuid>` getAndDelete 一次性，TTL 30s。签发侧 Phase 2.2 起迁至 auth-svc（`POST /api/v1/auth/tickets/ws`，key/value/TTL 契约与消费侧逐字对齐）；chat-svc 旧签发端点 `POST /messages/ws-ticket` 已于 Phase 2.3 标 `@Deprecated`（compat 保留） |
| 应用票据 | auth-svc `TicketService` | Redis `auth:ticket:<uuid>` TTL 600s；`POST /api/v1/auth/tickets/exchange` 白名单校验→getAndDelete 单次消费→签发 aud=appId 的受限 access JWT（scope 来自 `auth.ticket.clients.<appId>.scopes`） |
| IM 事件广播 | chat-svc `ImEventPublisher`（Redis Pub/Sub `convertAndSend`） | 同服务多实例事件分发，失败抛 `IllegalStateException`（在事务内调用，需注意）；非 MQ |
| 规则缓存失效广播 | game-core `RuleConfigInvalidationPublisher` / `RuleConfigInvalidationConfig`（频道 `game:rule-config:invalidate`） | 规则发布/灰度/回滚/手动刷新后，在事务 `afterCommit` 广播 `difficulty`、`genetic` 或 `*`；订阅端只失效本地 Caffeine 缓存、不预加载；Redis 故障只告警，本实例仍立即生效，其他实例待下次手动刷新或重启收敛 |

## 六、改造期间的维护检查点

- [x] auth-svc 迁移（Phase 2.2 已完成）：`/api/v1/auth/**` 网关路由切至 auth-svc；上表存量 6 处 user-svc internal 端点归属不受影响（用户资料/好友仍在 user-svc）；新增 auth→user 4 条链路（getByUsername/createUser/deleteUser/touchLastLogin）已登记入表
- [x] user-svc 剥离认证（Phase 2.3 已完成）：删除 AuthController/AuthService/AuthServiceImpl/UserDetailsServiceImpl 及 SecurityConfig 签发侧 Bean（password 列保留不再写入）；chat-svc 旧 ws-ticket 签发端点标 `@Deprecated`；前端 getWsTicket 切 `/api/v1/auth/tickets/ws`
- [x] game-core 领域分包（Phase 3.1 已完成）：`InternalPlayerDataController`、`InternalBootstrapController`、admin 代理端点路径不变，包结构调整（迁移至 `domain.*` 二级包）不影响本表；Phase 3.3 逐条核对：13 条 HTTP 链路的超时（集群内统一 connect 2s / read 3s，LLM 外呼 3s / 15s）与降级策略均与上表一致，无代码缺口
- [ ] 新增 internal 链路：先在本表登记，再合码（code review 必查项）
