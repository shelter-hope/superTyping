# superTyping 全链路排查报告（2026-12-02）

> 范围：前端路由中心、请求中心、前后端 API 契约全链路。
> 方式：静态走查 + 逐接口比对（`app-64/src/services/*` 全部 11 个文件、约 160 个调用点 ↔ `typingGame` 9 个服务的 controller/DTO/配置）+ 网关路由表交叉验证。
> 基线：工作区存在此前 UI/头像相关未提交改动，本文只做只读排查，未改动任何业务代码；构建与测试未重跑（本轮无代码变更）。
> 参照缺陷：消息中心曾用 `'/messages'` 判断路径（真实路由 `/apps/social/messages`）导致永久“载入中”，已修复。本文把“路径/契约假设与真实值不一致”作为重点同类风险排查。
>
> **状态（2026-12-02）**：本文 25 项问题已全部分阶段修复并通过自动化验证，逐项方案与验证结果见 [fullstack-audit-fix-log-2026-12-02.md](./fullstack-audit-fix-log-2026-12-02.md)。

---

## 一、结论摘要

| 等级 | 数量 | 说明 |
|------|------|------|
| P0 阻断 | 1 | 群聊、贴纸全部接口经网关 404，功能整体不可用 |
| P1 严重 | 3 | 邀请入群必失败；令牌过期后前端“假登录”；对局记录可越权读取 |
| P2 一般 | 5 | 超时/取消、IM 安全与重连、Blob 错误解析、登录回跳、开发态 CORS |
| P3 提示 | 16 | 类型契约、错误态、死代码、开发体验与防复发问题 |

**核心判断**：路由中心除 `App.tsx` 的沉浸式判断外，未再发现“路径判断永远不成立”的同类阻断缺陷；请求中心的拦截器、单飞刷新、参数序列化主链路正确；风险集中在 **网关路由覆盖不全** 与 **前后端字段/类型契约漂移**。

---

## 二、问题清单

### 2.1 P0（阻断）

| 编号 | 模块 | 位置 | 问题与影响 | 建议 |
|------|------|------|------------|------|
| F-01 | API 契约 / 网关 | [application.yml](file:///a:/project/IDEA_java/superTyping/typingGame/api-gateway/src/main/resources/application.yml#L89-L95)、[GroupController.java](file:///a:/project/IDEA_java/superTyping/typingGame/chat-svc/src/main/java/com/typinggame/chat/controller/GroupController.java#L33)、[StickerController.java](file:///a:/project/IDEA_java/superTyping/typingGame/chat-svc/src/main/java/com/typinggame/chat/controller/StickerController.java#L26)、[social.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/services/social.ts#L141-L243) | 网关 `chat-service` 只声明 `Path=/api/v1/messages/**`，而 chat-svc 实际暴露 `/api/v1/groups`、`/api/v1/stickers`；前端已大量调用。经网关访问一律 404：创建群、我的群、群成员、邀请/移出/退群/解散/公告/禁言、贴纸增删改排序全部不可用 | 在 `chat-service` 路由的 `Path` 追加 `/api/v1/groups/**,/api/v1/stickers/**`（同 game-core 多前缀先例） |

### 2.2 P1（严重）

| 编号 | 模块 | 位置 | 问题与影响 | 建议 |
|------|------|------|------------|------|
| F-02 | API 契约 | [social.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/services/social.ts#L216-L217)、[InviteGroupRequest.java](file:///a:/project/IDEA_java/superTyping/typingGame/chat-svc/src/main/java/com/typinggame/chat/dto/InviteGroupRequest.java#L10-L12) | 前端发 `{ userIds }`，后端 DTO 只认 `memberIds` 且 `@NotEmpty` 校验。邀请入群必然 400「请选择邀请成员」，且随 F-01 一起被掩盖 | 请求体改为 `{ memberIds: userIds }` |
| F-03 | 请求中心 | [client.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/db/client.ts#L92-L119)、[client.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/db/client.ts#L141-L144)、[AuthContext.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/contexts/AuthContext.tsx#L36-L62) | 刷新失败时只 `localStorage.removeItem`，未通知 `AuthContext`、未跳登录。`user` 仍非空，页面继续以旧会话渲染并反复 401，用户看不到重新登录入口 | 清理会话时派发事件（或注入回调）同步置空 `user/profile` 并 `navigate('/login')`；`AuthContext` 401 分支同样删双 token |
| F-04 | API 契约 / 越权 | [GameRecordController.java](file:///a:/project/IDEA_java/superTyping/typingGame/game-core-svc/src/main/java/com/typinggame/game/domain/record/controller/GameRecordController.java#L44-L78)、[game.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/services/game.ts#L17-L40) | `/game/records?userId=`、`/game/best?userId=`、`/game/records/{id}` 直接信任入参/路径 id，无归属校验；同项目 `/stats/*` 有 `ensureSelf`，标准不一致。任意登录用户可读他人对局记录与详情 | 忽略客户端 `userId`，或校验 `userId == 当前登录用户`；`/{id}` 先查归属再返回 |

### 2.3 P2（一般）

| 编号 | 模块 | 位置 | 问题与影响 | 建议 |
|------|------|------|------------|------|
| F-05 | 请求中心 | [client.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/db/client.ts#L30)、[ai.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/services/ai.ts#L26-L29)、[application-local.yml](file:///a:/project/IDEA_java/superTyping/typingGame/ai-svc/src/main/resources/application-local.yml#L24-L25) | 全局超时 15s；AI 同步对话、头像/附件/词库上传共用该值。后端 LLM 读超时同为 15s，慢响应时前端先断，上传大文件也易失败 | AI 与上传单独设 60s（`timeout` 覆盖），抽象为超时常量 |
| F-06 | 请求中心 / 安全 | [imSocket.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/services/imSocket.ts#L106-L117)、[imSocket.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/services/imSocket.ts#L141-L171) | 票据接口失败时回退把长效 token 放 URL（会进访问日志/代理）；断线重连不刷新 token，失效后无限按 ≤15s 重连；心跳只发 PING、无 PONG 超时，半开连接不会重建 | 回退前先刷新一次；重连失败指数退避并提示；PONG 超时主动 `close()` |
| F-07 | 请求中心 | [client.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/db/client.ts#L64-L71)、[social.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/services/social.ts#L274-L277) | 统一响应拦截器对 `responseType: 'blob'` 读不到 `code`；若网关/后端以 200 返回 JSON 错误体，错误 JSON 会被当附件下载 | Blob 请求按 `Content-Type` 判断，非二进制时解析 JSON 并抛错 |
| F-08 | 路由中心 | [ProtectedRoute.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/components/common/ProtectedRoute.tsx#L27-L33)、[LoginPage.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/pages/LoginPage.tsx#L41) | 未登录跳 `/login` 不带来源，登录后固定回 `/`，深链（如 `/apps/settings`、`/apps/admin`）必丢；非管理员访问 admin 静默回首页无提示 | 跳转带 `state.from`，登录成功后回跳；无权限给出提示页 |
| F-09 | 请求中心 / 部署 | [vite.config.ts](file:///a:/project/IDEA_java/superTyping/app-64/vite.config.ts#L7-L22)、[application-dev.yml](file:///a:/project/IDEA_java/superTyping/typingGame/api-gateway/src/main/resources/application-dev.yml#L10-L14) | 开发态无 `server.proxy`，直连 `:8080` 完全依赖网关 CORS；dev profile 的 `CORS_ALLOWED_ORIGIN` 无默认值，缺环境变量即跨域全挂（local profile 有默认值，容易误判为已配置） | 本地加 Vite 代理，或给 dev 提供安全默认值并在启动脚本中显式注入 |

### 2.4 P3（提示）

| 编号 | 模块 | 位置 | 问题与影响 | 建议 |
|------|------|------|------------|------|
| F-10 | 请求中心 | [client.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/db/client.ts#L28-L38)、[AdminPage.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/pages/AdminPage.tsx#L178-L191)、[LeaderboardPage.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/pages/LeaderboardPage.tsx#L67-L104) | 无 `AbortController`/`signal` 能力，页面加载函数无 `cancelled` 守卫；切页后请求仍回写已卸载组件 | services 透传可选 `signal`，或页面统一加取消守卫 |
| F-11 | 请求中心 | [useChatSession.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/features/im/useChatSession.ts#L128-L148)、[useChatSession.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/features/im/useChatSession.ts#L180-L189) | 进入单聊时初始化 effect 调一次 `loadMessages`，`imStatus==='open'` effect 又调一次，共享 socket 已连接时立即双发历史请求 | 初始拉取收敛到一处，或按会话 id + 时间窗去重 |
| F-12 | 请求中心 / 部署 | [WebConfig.java](file:///a:/project/IDEA_java/superTyping/typingGame/user-svc/src/main/java/com/typinggame/user/config/WebConfig.java#L14-L22)、[application.yml](file:///a:/project/IDEA_java/superTyping/typingGame/api-gateway/src/main/resources/application.yml#L15-L16) | user-svc 自带 CORS（`allowCredentials=true`，硬编码 origin），与网关注入头并存；当前靠网关 `DedupeResponseHeader RETAIN_FIRST` 兜底，绕过网关直连会出现重复响应头 | 统一只在网关做 CORS，服务内删除 `addCorsMappings` |
| F-13 | 请求中心 | [LeaderboardPage.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/pages/LeaderboardPage.tsx#L91-L104) | 排行榜加载失败只 `console.error`，`loading=false` 后渲染空榜，失败与“无数据”不可区分 | 增加 error 状态与重试按钮 |
| F-14 | 路由中心 | [social.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/workbench/apps/social.tsx#L20-L25) | 社交应用无 `path: ''` 根路由（其余 6 个应用均有），直接访问 `/apps/social` 落入 404/重定向；宫格入口用 `homePath` 暂不受影响 | 补根路由指向消息中心 |
| F-15 | 路由中心 | [App.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/App.tsx#L44-L48)、[buildRoutes.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/workbench/buildRoutes.tsx#L29-L40)、[types.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/workbench/types.ts#L23) | Manifest 已声明 `immersive`，但构建路由时未透传；`App.tsx` 用 `includes('/game')`、`includes('/chat/')` 子串猜测，未来远程应用/算法 id 含这些片段会误隐藏页脚，`endsWith('/chat')` 恒不成立 | 由路由配置透传 `immersive`，按当前匹配路由判定 |
| F-16 | 路由中心 | [App.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/App.tsx#L54-L74)、[ProtectedRoute.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/components/common/ProtectedRoute.tsx#L19-L25) | 路由表已注册 `*` 404，尾部再写 `*` → Navigate 属死代码；且所有路由（含公开页）都等待全局 `loading`，登录页/首页存在双重加载态 | 删除尾部通配；仅 `requireAuth/requireAdmin` 路由等待认证加载 |
| F-17 | 路由中心 | [SearchDialog.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/features/im/SearchDialog.tsx#L42-L45)、[FriendsPage.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/pages/FriendsPage.tsx#L258-L260) | 页面仍写 `/chat/...`、`/messages` 等旧路径，依赖 `LegacyRedirect` 二次跳转；功能可用，但每次跳转多一次重定向，且与消息中心同类“路径假设”风险面 | 统一抽路由常量，逐步直连 `/apps/*` |
| F-18 | API 契约 | [GameController.java](file:///a:/project/IDEA_java/superTyping/typingGame/game-core-svc/src/main/java/com/typinggame/game/domain/game/controller/GameController.java#L20-L44)、[game.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/services/game.ts#L190-L228)、[user.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/services/user.ts#L31-L35)、[GameRecordController.java](file:///a:/project/IDEA_java/superTyping/typingGame/game-core-svc/src/main/java/com/typinggame/game/domain/record/controller/GameRecordController.java#L49-L52) | 一批“看似有接口、实际无效果”的契约：`/game/config|state|params|round-data|export` 为空实现；`getAllProfiles` 未分页且无调用方；`getUserGameRecordsByDateRange` 传 `YYYY-MM-DD` 但后端要求 ISO DATE_TIME；`getUserRank` 的 `userId` 形参从未发送 | 删除未使用封装与空实现端点，或标注 deprecated；日期参数统一 ISO |
| F-19 | API 契约 | [auth.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/services/auth.ts#L21-L24)、[UserDTO.java](file:///a:/project/IDEA_java/superTyping/typingGame/libs/kernel/src/main/java/com/typinggame/dto/user/UserDTO.java#L6-L12) | `/auth/me` 返回 `UserDTO`（仅 userId/username/nickname/avatar/role），前端强转 `Profile`（含 signature/status 等可选字段），首屏会出现 undefined，随后才被 `getProfile` 覆盖 | 定义独立 `AuthUser` 类型，或后端补全字段 |
| F-20 | API 契约 | [social.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/services/social.ts#L216-L240) | `inviteGroupMembers`、`updateGroupAnnouncement` 声明 `Promise<boolean>`，后端返回 `GroupDTO`；调用方按 truthy 判断虽可“碰巧通过”，但类型契约错误 | 按后端实际返回类型修正 |
| F-21 | API 契约 | [stats.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/services/stats.ts#L25-L45)、[CharacterStatsController.java](file:///a:/project/IDEA_java/superTyping/typingGame/game-core-svc/src/main/java/com/typinggame/game/domain/stats/controller/CharacterStatsController.java#L40-L57) | 前端字符统计传 `userId`，后端方法未声明该参数、恒取当前用户；与 `/stats/*` 的 `ensureSelf` 语义不一致，易误用 | 删除无效 `userId` 入参，或后端显式校验 |
| F-22 | 请求中心 | [main.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/main.tsx#L19-L26)、[AdminPage.tsx](file:///a:/project/IDEA_java/superTyping/app-64/src/pages/AdminPage.tsx#L178-L181) | `StrictMode` 下开发态 effect 双执行，管理概览/排行榜等无去重的首屏请求双发（生产不触发） | 页面按需加 `useRef` 去重，或接受开发态噪声 |
| F-23 | 工程保障 | [package.json](file:///a:/project/IDEA_java/superTyping/app-64/package.json#L7) | `build` 仅 `vite build`，不做 `tsc` 类型检查；未使用变量、类型错误不会阻断交付（如 `ProtectedRoute` 解构了未使用的 `profile`） | 增加 `tsc --noEmit` 门禁或 `vite-plugin-checker` |
| F-24 | 路由中心 | [registry.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/workbench/registry.ts#L54-L59) | 远程应用冲突只做 id/basePath/order 精确相等，不校验前缀/嵌套路径；可注册 `/apps`、`/apps/social/messages` 破坏静态路由唯一性 | 复用非前缀断言，并与展开后的 fullPath 集合查重 |
| F-25 | 请求中心 | [client.ts](file:///a:/project/IDEA_java/superTyping/app-64/src/db/client.ts#L21-L26) | `resolveBackendAssetUrl` 对无前导斜杠且已含 `uploads/` 的路径会拼成 `/uploads/uploads/...`；若 `VITE_BACKEND_BASE_URL` 配成带 context-path 的直连地址，静态资源地址随之错误 | 规整路径（去重 `uploads/` 前缀）并约定 base URL 只到网关根 |

---

## 三、P0/P1 详细分析

### F-01 网关未覆盖群聊/贴纸（P0）

- 网关路由表只维护一份（`api-gateway/src/main/resources/application.yml`），`chat-service` 的路由谓词是 `Path=/api/v1/messages/**`。
- chat-svc 的 `GroupController` 在类级映射 `/api/v1/groups`，`StickerController` 在 `/api/v1/stickers`，服务 `context-path=/chat-svc`；网关没有任何规则能把 `/api/v1/groups/**`、`/api/v1/stickers/**` 转发到 chat-svc。
- 前端 `social.ts` 已经完整封装并有多处调用：`MessageCenterPage` 的“创建群聊”、`ChatPage` 的群会话、群成员/公告/禁言、贴纸选择与排序。
- 结果是功能整体 404，而不是局部降级。
- `GatewayRouteConsistencyTest` 只校验“已存在路由”的 `lb://` 与 `PrefixPath` 一致、context-path 配对，**不校验 controller 覆盖**，因此该缺口不会被现有门禁拦住。

**修复**：在 `chat-service` 路由的 `Path` 中追加两个前缀：

```yaml
- id: chat-service
  uri: lb://chat-svc
  predicates:
    - Path=/api/v1/messages/**,/api/v1/groups/**,/api/v1/stickers/**
  filters:
    - StripPrefix=0
    - PrefixPath=/chat-svc
```

### F-02 邀请入群字段不匹配（P1）

前端 `inviteGroupMembers(groupId, userIds)` 发送 `{ userIds }`；后端 `InviteGroupRequest` 字段为 `memberIds` 且带 `@NotEmpty(message = "请选择邀请成员")`。Spring 绑定后 `memberIds` 为空，直接 400。与 F-01 叠加时，先被网关 404 掩盖，修好网关后此问题会立即暴露。

### F-03 令牌失效后的“假登录”（P1）

`client.ts` 的 401 分支在刷新失败时调用 `clearSession()`，只删除 `auth_token` / `refresh_token`。`AuthContext` 没有监听 storage 事件，也没有对外暴露“强制登出”的方法，因此 `user` 保持原值：

- 受保护页面继续渲染；
- 后续请求继续带旧 token（拦截器从 localStorage 读，已空则不带）→ 连续 401；
- 用户看不到登录页，只能手动刷新。

同时 `AuthContext.checkSession` 的 401 分支只删 `auth_token`，残留 `refresh_token`，与 `clearSession` 清理范围不一致。

**修复**：抽出唯一的 `forceSignOut()`（双 token + `setUser(null)` + `navigate('/login', { state: { from } })`），拦截器与 `AuthContext` 共用。

### F-04 对局记录越权（P1）

`GameRecordController#getRecords` 在 `userId` 非空时直接按该值查询；`getRecordDetail(id)` 按记录 id 查询且不校验归属；`getBestRecord` 同样接受任意 `userId`。同文件的 `uploadRecord` 使用当前登录用户，`/stats/*` 也有 `ensureSelf`，说明这是遗漏而非设计。

**修复**：`getRecords` 忽略客户端传入的 `userId`（或校验等于当前用户）；`getRecordDetail` 查询后校验 `record.userId == 当前用户`，否则 403。

---

## 四、已核查无问题的范围（覆盖证明）

| 检查项 | 结论 |
|--------|------|
| 路由重复/别名目标 | 静态路由唯一；16 条旧路径别名目标均对应真实 `basePath`；`/chat/group/:groupId` 与 `/chat/:friendId` 无匹配冲突 |
| 路由参数 | `ChatPage` 对 `friendId/groupId` 做 `parseInt` 并降级“未找到”；`LabPage` 非法 `algorithmId` 重定向；跳转方均传参 |
| 权限字段 | `isAdmin` 取自 `profile.role === 'admin'`，与 `types/database.ts` 的 `UserRole` 一致 |
| 请求规范 | `pages/components/features` 中 axios/fetch/XMLHttpRequest 直调为 0；硬编码 `localhost:8080`、`/api/v1` 仅出现在 `db/client.ts`；`@/db/api` 残留 import 为 0 |
| 401 刷新单飞 | `refreshSession.ts` 单飞正确；refresh 走裸 `axios` 且被 `shouldRefresh` 排除，无自触发死循环；并发 401 共用 pending 后各自重放 |
| 错误对象 | 保留后端 `code/msg/data`；400/401/403/404/500 有默认文案；登录失败 401 映射为“用户名或密码错误” |
| 参数序列化 | `paramsSerializer.indexes: null` 与后端 `@RequestParam List` 约定一致；当前无数组参数调用 |
| 分页 | AI 会话/消息 `page` 从 1 起、`items/total` 与后端一致；Lab 快照使用 Spring `Page` 的 `content/totalElements`，前端类型匹配；管理端分页参数一致 |
| 网关前缀/context-path | 除 F-01 外，auth/workbench/user/game/stats/model/leaderboard/ai/lab/dictionary/admin/messages/ws 均配对正确；`/internal/**` 未被网关暴露 |
| 其余接口 | auth（login/signup/refresh/me/logout/change-password/tickets）、user/profile/sound、friends、messages（14 个端点）、dictionary、ai、game 配置/轮次/记录上传、stats、lab、admin 聚合与代理均逐一对上 |
| WebSocket | `/ws/im` 与网关 `Path=/ws/**`、chat-svc `context-path` 一致；一次性票据通过 `/api/v1/messages/ws-ticket` 获取 |
| 层级规范 | controller 未注入 repository、未返回 entity；跨服务仅走 `support.client`（本轮未发现新增违规） |

---

## 五、修复优先级与验证方式

1. **立即修（阻断）**：F-01 网关路由 → 重启网关后，用真实登录态验证“创建群聊 → 邀请成员 → 群发消息 → 贴纸添加/排序”主流程。
2. **紧随修**：F-02 字段名、F-04 越权校验、F-03 强制登出。验证：邀请接口返回值、未授权用户访问他人记录应 403、手动删 `auth_token` 后应跳登录。
3. **本迭代修**：F-05 超时、F-07 Blob 解析、F-06 IM 握手、F-08 登录回跳、F-09 开发态 CORS。
4. **排期清理**：P3 清单，优先 F-18（假接口）与 F-23（类型门禁），其余随相关页面改动顺手处理。

**门禁建议**：
- 后端：`cd typingGame; mvn -o test`（含 `GatewayRouteConsistencyTest`）；改网关后补跑 `deploy/smoke.ps1`。
- 前端：`cd app-64; npm test && npm run build`。
- 手工回归：登录 → 消息中心 → 单聊 → 建群/邀请/群聊 → 贴纸 → 排行榜 → 个人资料（含头像上传）。

---

## 六、防复发建议

1. **网关覆盖测试**：在 `GatewayRouteConsistencyTest` 增加“controller 类级 `@RequestMapping` 前缀必须被某条网关 `Path` 覆盖”的断言（排除 `/api/v1/internal/**`），从机制上防止 F-01 复发。
2. **路由常量单一来源**：把 `/apps/*`、`/chat/*` 收敛为常量/生成函数，页面禁止手写旧路径，消除“路径假设不一致”这一类缺陷。
3. **契约类型同源**：`services/*` 的返回类型尽量与后端 DTO 一一对应（至少分页、群组、认证用户三类），避免 `as unknown as Profile` 式强转。
4. **统一异步三态**：抽 `useAsyncData`（loading/empty/error + 取消守卫），替换页面里“只 console.error”的加载函数。
5. **提交前类型检查**：将 `tsc --noEmit` 纳入 `npm run build` 或 CI，避免类型契约漂移在运行时才暴露。
