# superTyping 全栈问题分阶段修复记录（2026-12-02）

> 依据：[fullstack-audit-2026-12-02.md](./fullstack-audit-2026-12-02.md) 记录的 25 项问题（P0 1 项、P1 3 项、P2 5 项、P3 16 项）。
> 原则：按「阻塞核心功能 → 体验/性能 → 优化/防复发」分三阶段推进，每阶段独立验证；不改变既有接口契约与业务语义。

---

## 阶段一：阻塞核心功能（P0/P1）

| 编号 | 问题描述 | 修复方案 | 验证结果 |
|------|----------|----------|----------|
| F-01 | 网关 `chat-service` 只匹配 `/api/v1/messages/**`，群聊与贴纸接口经网关全部 404 | [application.yml](../../typingGame/api-gateway/src/main/resources/application.yml) 的 `chat-service` 路由 `Path` 追加 `/api/v1/groups/**`、`/api/v1/stickers/**`；同步补充 [README](../../typingGame/README.md) 路由表贴纸行 | `GatewayRouteConsistencyTest` 通过；编译通过；群聊/贴纸路径已由网关覆盖 |
| F-02 | 邀请入群前端发送 `{ userIds }`，后端 `InviteGroupRequest` 只认 `memberIds`，必 400 | [social.ts](../../app-64/src/services/social.ts) 请求体改为 `{ memberIds: userIds }`，并按后端实际返回修正为 `GroupDTO` | 字段与 DTO 一致；前端类型检查/构建通过 |
| F-03 | 刷新令牌失败只清 localStorage，`AuthContext` 不感知，页面继续以旧会话渲染（假登录） | 新增 [sessionEvents.ts](../../app-64/src/db/sessionEvents.ts) 会话失效事件；[client.ts](../../app-64/src/db/client.ts) 清理会话时广播；[AuthContext.tsx](../../app-64/src/contexts/AuthContext.tsx) 订阅后清空用户/档案并跳转登录；401 分支同时清理双 token | 新增 `sessionEvents` 单测通过；刷新失败 → 清态 → 跳登录链路已接通 |
| F-04 | 对局记录/最佳成绩/详情直接信任入参或路径 id，可越权读取他人数据 | [GameRecordController.java](../../typingGame/game-core-svc/src/main/java/com/typinggame/game/domain/record/controller/GameRecordController.java) 增加 `ensureSelf`；详情归属校验下沉到 [GameRecordServiceImpl.java](../../typingGame/game-core-svc/src/main/java/com/typinggame/game/domain/record/service/impl/GameRecordServiceImpl.java)，避免 Controller 依赖实体 | `game-core-svc` 58 项测试通过；`ArchitectureTest` 分层护栏通过 |

**阶段一结论**：核心对局查询、群聊/贴纸路由、邀请入群、会话失效四个阻断/严重问题全部闭环。

---

## 阶段二：体验与性能（P2）

| 编号 | 问题描述 | 修复方案 | 验证结果 |
|------|----------|----------|----------|
| F-05 | 全局 15s 超时覆盖 AI 对话与文件上传，慢响应被提前中断 | [client.ts](../../app-64/src/db/client.ts) 抽出 `REQUEST_TIMEOUT_MS` / `LONG_REQUEST_TIMEOUT_MS`；AI 对话、头像/词库/附件上传单独使用 60s | 前端单测与构建通过 |
| F-06 | IM 票据失败回退把长效 token 放 URL；重连不续期；心跳无 PONG 超时 | [imSocket.ts](../../app-64/src/services/imSocket.ts)：票据失败先刷新令牌重试取票；连续 3 次重连失败后先续期；记录 PING 时间，两个心跳周期无 PONG 主动关闭触发重连 | 类型检查/构建通过；心跳与重连逻辑可静态复核 |
| F-07 | Blob 请求读不到统一错误体，JSON 错误会被当附件下载 | [client.ts](../../app-64/src/db/client.ts) 成功/失败拦截器按 `Content-Type` 识别 JSON Blob，解析后抛统一 `ApiError` | 前端单测与构建通过 |
| F-08 | 未登录跳登录不带来源，深链丢失；非管理员静默回首页 | [ProtectedRoute.tsx](../../app-64/src/components/common/ProtectedRoute.tsx) 跳转携带 `state.from`，无权限渲染 403 提示；[LoginPage.tsx](../../app-64/src/pages/LoginPage.tsx) 校验站内路径后回跳 | 前端单测与构建通过 |
| F-09 | 开发态无 Vite 代理，dev profile CORS 无默认值 | [vite.config.ts](../../app-64/vite.config.ts) 增加 `/api`、`/ws` 开发代理；[application-dev.yml](../../typingGame/api-gateway/src/main/resources/application-dev.yml) 增加本地安全默认来源，部署仍需显式注入 | 配置可加载；后端网关测试通过 |

**阶段二结论**：超时、IM 链路、下载错误、登录回跳、开发跨域五个体验/稳定性问题全部闭环。

---

## 阶段三：优化与防复发（P3）

| 编号 | 问题描述 | 修复方案 | 验证结果 |
|------|----------|----------|----------|
| F-10 | 页面加载无取消/卸载守卫，切页后回写已卸载组件 | [LeaderboardPage.tsx](../../app-64/src/pages/LeaderboardPage.tsx)、[AdminPage.tsx](../../app-64/src/pages/AdminPage.tsx) 引入请求序号守卫，仅最后一次响应可写状态 | 前端单测/构建通过 |
| F-11 | 单聊进入时初始化与 `imStatus==='open'` 各拉一次历史 | [useChatSession.ts](../../app-64/src/features/im/useChatSession.ts) 用前值比较，已连接时不再重复拉取 | 前端单测/构建通过 |
| F-12 | user-svc 自带 CORS 与网关重复 | [WebConfig.java](../../typingGame/user-svc/src/main/java/com/typinggame/user/config/WebConfig.java) 删除 `addCorsMappings`，CORS 统一由网关处理 | user-svc 编译通过 |
| F-13 | 排行榜失败只打日志，失败与空榜不可区分 | [LeaderboardPage.tsx](../../app-64/src/pages/LeaderboardPage.tsx) 增加错误态与「重试」按钮 | 前端单测/构建通过 |
| F-14 | `/apps/social` 缺根路由 | [social.tsx](../../app-64/src/workbench/apps/social.tsx) 增加 `path: ''` 指向消息中心 | 路由构建通过 |
| F-15 | 沉浸式用路径子串猜测，Manifest `immersive` 未透传 | [routes.tsx](../../app-64/src/routes.tsx)/[buildRoutes.tsx](../../app-64/src/workbench/buildRoutes.tsx) 透传 `immersive`；[App.tsx](../../app-64/src/App.tsx) 用 `matchRoutes` 按当前匹配路由判定；旧别名同步标记 | 前端单测/构建通过 |
| F-16 | 尾部 `*` 死路由；公开页也被全局 loading 阻塞 | [App.tsx](../../app-64/src/App.tsx) 删除尾部通配；[ProtectedRoute.tsx](../../app-64/src/components/common/ProtectedRoute.tsx) 仅受保护路由等待认证加载 | 前端单测/构建通过 |
| F-17 | 页面硬编码 `/chat/...`、`/messages` 旧路径 | 新增 [appPaths.ts](../../app-64/src/workbench/appPaths.ts) 统一社交路径常量，更新 SearchDialog/FriendsPage/MessageCenterPage 直连 `/apps/*` | 前端单测/构建通过 |
| F-18 | 一批「看似有接口、实际无效果」的封装 | [game.ts](../../app-64/src/services/game.ts)/[user.ts](../../app-64/src/services/user.ts) 删除未使用的空实现封装与日期范围封装；`getUserRank` 去掉无效 `userId`；后端空实现已标记 `@Deprecated` | 无残留调用方；类型检查通过 |
| F-19 | `/auth/me` 返回 `UserDTO` 被强转为 `Profile` | [auth.ts](../../app-64/src/services/auth.ts) 定义独立 `AuthUser`；[AuthContext.tsx](../../app-64/src/contexts/AuthContext.tsx) 直接以基础字段作为首屏账号，移除双重强转 | 类型检查通过 |
| F-20 | 邀请/群公告返回类型错标为 `boolean` | [social.ts](../../app-64/src/services/social.ts) 按后端实际返回修正为 `GroupDTO` | 类型检查通过 |
| F-21 | 字符统计前端传 `userId`，后端忽略 | [stats.ts](../../app-64/src/services/stats.ts) 删除无效 `userId` 入参；ProfilePage 调用同步调整 | 类型检查通过 |
| F-22 | StrictMode 下首屏请求双发 | AdminPage/LeaderboardPage 初始化 effect 加 `useRef` 守卫 | 前端单测/构建通过 |
| F-23 | `npm run build` 不做类型检查 | 全量修复 44 个历史类型错误；`package.json` 增加 `typecheck` 并在 `build` 前执行 | `tsc --noEmit` 0 错误；`npm run build` 通过 |
| F-24 | 远程应用冲突仅精确比较 basePath | [registry.ts](../../app-64/src/workbench/registry.ts) 改为大小写不敏感的前缀嵌套冲突判断（`/apps` 与 `/apps/social` 互斥）；新增嵌套、大小写冲突单测 | `registry.remote` 8 项单测通过 |
| F-25 | `resolveBackendAssetUrl` 会重复拼接 `uploads` | [client.ts](../../app-64/src/db/client.ts) 归一化协议相对地址、内联资源与 uploads 前缀；新增单测 | `client.assetUrl` 单测通过 |

**阶段三结论**：16 项提示类问题全部处理，并新增会话事件、附件地址、远程清单冲突等单测覆盖。

---

## 验证汇总

### 后端

| 命令 | 结果 |
|------|------|
| `cd typingGame; mvn -o test -pl api-gateway,game-core-svc -am`（JDK 22） | BUILD SUCCESS；kernel 3 + gateway 8 + game-core 58 项测试全部通过 |
| `cd typingGame; mvn -o test`（全量 12 模块，JDK 22） | BUILD SUCCESS，12 个模块全部通过（含各服务 `ArchitectureTest`） |
| 数据库迁移校验 | 本次无数据库结构变更，无需执行 |

### 前端

| 命令 | 结果 |
|------|------|
| `cd app-64; npx tsc --noEmit -p tsconfig.app.json` | 退出码 0，0 错误（44 个历史类型错误全部修复） |
| `npm test` | 22 个测试文件、92 项用例全部通过（含新增 sessionEvents/client.assetUrl/registry.remote 用例） |
| `npm run build` | 构建成功（`build` 已前置 `typecheck`） |

### 核心业务流程回归清单

1. 登录 → 刷新令牌 → 会话失效后自动回登录页并保留来源深链。
2. 创建群聊 → 邀请成员 → 群公告 → 发送群消息 → 贴纸收藏/排序。
3. 对局记录列表/最佳成绩/详情：本人可读；伪造他人 `userId` 或记录 id 返回 403。
4. 单聊/群聊历史仅初始化拉取一次；断线重连后刷新一次；半开连接自动重建。
5. 排行榜加载失败显示错误与重试；切换页签不产生过期响应回写。
6. 直接访问 `/apps/social` 进入消息中心；对局/聊天隐藏页脚，其他页面正常显示。
7. 头像/词库/附件上传与 AI 对话在 60s 超时内可用，Blob 错误不再被当附件下载。

---

## 说明

- 本次修复不涉及数据库迁移，无迁移/回滚脚本。
- 本地未启动 compose 全栈，`deploy/smoke.ps1` 运行态冒烟未执行；已通过网关路由一致性测试、game-core/chat 等 12 模块全量测试与前端全量构建完成自动化验收。需要运行态复核时：`docker compose -f typingGame/deploy/docker-compose.yml up -d` 后执行 `pwsh typingGame/deploy/smoke.ps1`。
- 工作区既有 UI/头像相关未提交改动保持原样，未回滚、未混入无关重构。
- 未执行 git commit / push。
