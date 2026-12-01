# 跨服务 internal 调用图谱（internal-call-map）

> 版本：v1.0（2026-12-01，工作台演进计划 Phase 0 交付物）
> 目的：全量登记 `/api/v1/internal/**` 跨服务调用链路（调用方 → 被调方 → 用途 → 超时 → 降级策略），为服务拆分、认证迁移（auth-svc）、领域分包提供改造基线视图，防止迁移漏改。
> 维护约定：**任何新增/修改/删除 internal 链路的改动，必须同步更新本表**；本表与代码不一致时以代码为准并立即修表。

## 一、调用链总表（按调用方分组）

### admin-svc（RestTemplate `adminRestTemplate`，connect 2s / read 3s，见 `config/AdminClientConfig.java`）

| Client | 目标服务 | 目标路径 | 用途 | 降级策略 |
|---|---|---|---|---|
| `AdminOverviewClient` | user / game-core / chat / dict（section→service 映射硬编码于 `AdminLocalController`） | `/api/v1/internal/admin/overview/{section}` | 管理端数据概览汇总 | 单段失败 `log.warn` + return null，整页不中断（`fetchSection`） |
| `AdminProxyClient` | user / game-core / chat / dict / ai / lab（`AdminRoutes.resolveTargetService` 路由） | `/api/v1/internal/admin/**`（透传前端 `/api/v1/admin/**`） | 管理端 HTTP 通配代理 | `HttpStatusCodeException` 原样回传下游状态码与响应体；**连接类异常无降级**（500 兜底） |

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

### user-svc（RestTemplate `userRestTemplate`，connect 2s / read 3s，见 `config/UserClientConfig.java`）

| Client | 目标服务 | 目标路径 | 用途 | 降级策略 |
|---|---|---|---|---|
| `GameCoreBootstrapClient` | game-core-svc | `/api/v1/internal/bootstrap-user/{userId}` | 新用户注册后初始化对局侧配置 | 异常 → `log.error`（完整堆栈），**不回滚**已写入账号 |

## 二、被调端点反向索引（internal 端点 ↔ 调用方）

| 被调 Controller | 基路径 | 端点 | 调用方 |
|---|---|---|---|
| user-svc `InternalUserController` | `/internal/users` | {userId}、batch、ids、{userId}/exists、{userId}/game-summary、{userId}/daily-stats | ai / chat / game-core 三方 |
| user-svc `InternalFriendController` | `/internal/friends` | can-message、ids | chat |
| 各服务 `InternalAdminController`（user/game-core/chat/dict/ai）+ dict `DictionaryAdminController` + game-core `GameRuleAdminController`（`/internal/admin/game-rules`）+ lab `LabAdminController` | `/internal/admin/**` | 分页列表 / PATCH / DELETE / overview 等 50+ 端点 | admin-svc `AdminProxyClient` 通配代理（前端经 `/api/v1/admin/**` 间接使用） |
| game-core `InternalPlayerDataController` | `/internal/player-data` | game-records、weak-chars | ai `GameCoreClient` |
| game-core `InternalBootstrapController` | `/internal` | bootstrap-user/{userId} | user `GameCoreBootstrapClient` |
| dict `InternalDictionaryController` | `/internal/dictionaries` | ids、words、practice | game-core `HttpWordSource` + `DictionaryPracticeClient` |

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
| WS 票据 | chat-svc `WsTicketService` + `ImHandshakeInterceptor` | 签发（`/api/v1/messages/ws-ticket`）与消费（WS 握手 `?ticket=`，Redis getAndDelete 一次性，TTL 30s）全链路在 chat-svc 进程内 + Redis，不经网关、不调其他服务；auth-svc 迁移时平移 |
| IM 事件广播 | chat-svc `ImEventPublisher`（Redis Pub/Sub `convertAndSend`） | 同服务多实例事件分发，失败抛 `IllegalStateException`（在事务内调用，需注意）；非 MQ |

## 六、改造期间的维护检查点

- [ ] auth-svc 迁移（Phase 2）：上表 6 处 user-svc internal 端点归属不受影响（用户资料/好友仍在 user-svc），仅 `/api/v1/auth/**` 网关路由切换
- [ ] game-core 领域分包（Phase 3）：`InternalPlayerDataController`、`InternalBootstrapController`、admin 代理端点路径不变，包结构调整不影响本表
- [ ] 新增 internal 链路：先在本表登记，再合码（code review 必查项）
