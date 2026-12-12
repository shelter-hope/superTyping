# API 接口文档（与前端实现对齐）

本文档依据当前仓库中的 **`src/db/client.ts`** 与 **`src/services/*.ts`** 整理（`src/db/api.ts` 已废弃，不再作为聚合出口），描述前端实际调用的接口。业务后端为 **Java（Spring Boot）REST**，路径前缀为 **`{VITE_BACKEND_BASE_URL}/api/v1`**。

后端采用微服务架构，前端通过 **API Gateway** 统一访问各微服务。

---

## 1. 基础约定

### 1.1 Base URL

| 配置 | 说明 |
|------|------|
| `VITE_BACKEND_BASE_URL` | API Gateway 根路径，默认 `http://localhost:8080`（见 `client.ts`） |
| 实际 API 前缀 | `{backendBaseUrl}/api/v1` |

### 1.2 统一响应体

Axios 响应体为 `ResultMessage<T>`（`client.ts`）：

```json
{
  "code": 200,
  "msg": "success",
  "data": { }
}
```

`code !== 200` 时，前端拦截器会 `reject`，错误信息取自 `msg`。

### 1.3 认证

- 登录/注册成功后，前端将 token 存入 `localStorage` 键 **`auth_token`**。
- 后续请求由 `apiClient` 自动附加：`Authorization: Bearer <token>`。
- 登出目前仅清除本地 token（`AuthContext.signOut`）。

### 1.4 API 服务层文件结构

前端 API 服务已按业务域拆分为多个文件：

| 文件 | 职责 | 目标微服务 |
|------|------|-----------|
| `src/services/auth.ts` | 认证相关 | auth-svc |
| `src/services/user.ts` | 用户资料、配置 | user-svc |
| `src/services/game.ts` | 游戏记录、排行榜、游戏配置 | game-core-svc |
| `src/services/stats.ts` | 字符统计、行为分析、趋势 | game-core-svc |
| `src/services/export.ts` | 个人数据导出（JSON/CSV 下载） | game-core-svc |
| `src/services/dictionary.ts` | 词库管理 | dict-svc |
| `src/services/friends.ts` | 好友关系：列表、搜索、申请、拉黑 | user-svc |
| `src/services/im.ts` | 会话、消息、群聊、表情包、附件、未读通知 | chat-svc |
| `src/services/ai.ts` | AI 助手、训练建议 | ai-svc |
| `src/services/admin.ts` | 管理后台 | admin-svc |

业务代码统一从 `src/services/<domain>.ts` 导入；`src/db/api.ts` 已废弃，禁止新增引用。

### 1.5 分页与错误码契约

- **分页**：请求统一使用 `page`（从 1 开始）、`pageSize`；响应为 `PageResult<T>`，即 `{ items, total, page, pageSize }`。后端契约在 `libs/kernel` 的 `com.typinggame.dto.common.PageResponse`，前端类型在 `src/types/pagination.ts`；新增分页接口必须复用，不得再定义自定义分页结构。
- **管理端兼容**：历史接口保留命名列表键（`{ users, total }`、`{ records, total }`、`{ logs, total }`），但同样返回 `total`、`page`、`pageSize`；`AdminPageResult<T>` 只声明 `items/total` 以兼容旧调用。
- **错误码**：错误响应沿用 `ResultMessage`，`code` 与 HTTP 状态码一致（400/401/403/404/405/409/500），后端统一取自 `com.typinggame.common.exception.ErrorCode`；前端按状态码与 `msg` 处理，不解析内部异常文本。
- **时间格式**：时间字段统一输出 ISO-8601 字符串（如 `2026-12-11T10:00:00`），由各服务 Spring Boot 默认 Jackson 配置保证，不单独自定义格式。

---

## 2. 认证 `/auth/*`

| 方法 | 路径 | 前端函数 | 请求体 / 备注 |
|------|------|----------|----------------|
| POST | `/auth/login` | （`AuthContext`） | `{ username, password }` → `data`: `{ accessToken, refreshToken, mustChangePassword, user }`；已启用 MFA 时返回 `{ mfaRequired: true, mfaToken, expiresIn }`（不含正式令牌）；连续 5 次账密错误后返回 429，默认冷却 15 分钟（`AUTH_LOGIN_MAX_FAILURES` / `AUTH_LOGIN_LOCK_MINUTES`） |
| POST | `/auth/mfa/login` | `verifyMfaRequest` | 匿名；Body：`{ mfaToken, code }`，`code` 为 6 位 TOTP 或一次性恢复码 → 正式登录响应；挑战令牌一次性、5 分钟有效（`AUTH_MFA_CHALLENGE_TTL_SECONDS`），验证失败与密码错误共享锁定计数 |
| GET | `/auth/mfa/status` | `fetchMfaStatus` | 需 Bearer；→ `{ enabled, required, recoveryCodesRemaining }`，`required` 表示当前角色被策略要求启用 |
| POST | `/auth/mfa/setup` | `beginMfaSetup` | 需 Bearer；生成未启用的 TOTP 密钥，→ `{ secret, otpauthUri }`；已启用返回 409，重复调用覆盖上次未确认密钥 |
| POST | `/auth/mfa/enable` | `enableMfa` | 需 Bearer；Body：`{ code }`（6 位）→ `{ recoveryCodes: string[] }`；恢复码只返回一次，服务端仅存哈希 |
| POST | `/auth/mfa/disable` | `disableMfa` | 需 Bearer；Body：`{ password, code }`（验证码或恢复码）；被角色策略强制时返回 409 |
| POST | `/auth/signup` | （`AuthContext`） | `{ username, password, nickname? }` → 同登录响应；自主注册 `mustChangePassword=false` |
| GET | `/auth/me` | `getCurrentUser` | 需 Bearer；用于会话恢复 |
| POST | `/auth/refresh` | （`db/client`） | Query：`refreshToken`；换发全新双 token，并按凭证库最新状态回填 `mustChangePassword` / `mfaEnrollmentRequired` |
| POST | `/auth/logout` | `signOutRequest` | Query：`refreshToken?`；吊销 access/refresh 双 token |
| POST | `/auth/change-password` | `changePassword` | Body：`{ oldPassword, newPassword, confirmPassword }`；需 Bearer；成功后清除强制改密标记 |
| DELETE | `/auth/account` | `deleteAccountRequest` | Body：`{ password, confirmText }`；`confirmText` 必须等于当前用户名；需 Bearer。成功删除该用户全部个人数据并吊销所有令牌；任一服务清理失败返回 `503`，账号保留可重试 |

> **强制改密**：`mustChangePassword=true` 时，带标记的令牌只允许访问 `change-password`、`logout`、`me`、`refresh`、`actuator` 与 `OPTIONS` 预检，其余请求返回 `403`，响应 `{"code":403,"msg":"首次登录需修改初始密码","data":null}`。前端 `ProtectedRoute` 会把用户引导到 `/settings`，改密成功后自动登出并跳转登录页。

> **双因素认证（MFA）**：默认全员可选启用；`AUTH_MFA_REQUIRED_ROLES` 配置的角色（逗号分隔，如 `admin,platform_admin`）未绑定时，登录仍成功但 access/refresh token 带 `mfaEnrollmentRequired` 声明，过滤器只放行 `/auth/mfa/*`、改密、登出、`me`、`refresh`、`actuator` 与 `OPTIONS`，其余请求返回 `403`，响应 `{"code":403,"msg":"请先启用双因素认证","data":null}`。前端 `ProtectedRoute` 引导到 `/settings` 完成绑定后要求重新登录。TOTP 密钥以 AES-GCM 密文落库，恢复码 BCrypt 哈希、用后即删，同一时间步验证码拒绝重放。

封装位置：登录/注册逻辑在 `AuthContext.tsx`，`getCurrentUser` 导出在 `auth.ts`。

---

## 3. 用户与资料 `/profiles/*`

| 方法 | 路径 | 前端函数 | Query / Body |
|------|------|----------|--------------|
| GET | `/profiles/{userId}` | `getProfile` | — |
| PATCH | `/profiles/{userId}` | `updateProfile` | `Partial<Profile>` |
| PATCH | `/profiles/me` | `updateMyProfile` | `Partial<Profile>` |
| POST | `/profiles/{userId}/avatar` | `uploadAvatar` | `multipart/form-data`，字段 `file` |
| GET | `/profiles` | `getAllProfiles` | 列表（注释提示可能需管理员权限） |
| GET | `/profiles/{userId}/stats` | `getUserStats` | — |

---

## 4. 用户配置与帮助

| 方法 | 路径 | 前端函数 | Body |
|------|------|----------|------|
| POST | `/user/config` | `saveUserConfig` | 任意配置对象；返回保存后的 `UserAppConfig` |
| GET | `/user/config` | `getUserConfig` | 返回当前登录用户 `UserAppConfig`，不存在时后端自动创建默认配置 |
| PATCH | `/user/sound-settings` | `updateSoundSettings` | `{ enabled: boolean }`，同步更新 `isMusic` 与 `isSoundEffect` |
| GET | `/user/training-goals/current` | `getCurrentTrainingGoal` | 当前自然周 / 自然月的目标与进度；未设置时 `data` 为 `null` |
| PUT | `/user/training-goals/current` | `saveCurrentTrainingGoal` | Body：`{ periodType: 'WEEK' \| 'MONTH', targetGames, targetAccuracy? }`；同周期幂等更新，切换周期归档旧目标 |

---

## 5. 游戏记录与对局 `/game/*`

| 方法 | 路径 | 前端函数 | 说明 |
|------|------|----------|------|
| POST | `/game/records` | `createGameRecord` | Body：`GameRecordUpload`；返回 `GameRecordUploadResult`（含 `recordId`、`currentDifficulty` 等） |
| GET | `/game/records` | `getUserGameRecords` / `getUserGameRecordsByDateRange` / `getAllGameRecords` | Query：`userId?`、`limit`、`startDate?`、`endDate?` |
| GET | `/game/best` | `getUserBestRecord` | Query：`userId`、`mode`（游戏模式） |

### 5.1 游戏配置与回合

| 方法 | 路径 | 前端函数 | Query / Body |
|------|------|----------|--------------|
| GET | `/game/config/recommend` | `getGameRecommend` | `gameMode?` |
| GET | `/game/config/next-round` | `getNextRound` | `sessionId?`、`roundNum`、`gameMode`、`customDictIds?`、`systemDictIds?`（数组由 axios 序列化） |
| POST | `/game/config/sessions` | `createGameSession` | Body：`{ gameMode }`；返回 `GameSessionResponse`（含 `sessionId`） |
| POST | `/game/rounds/{roundNum}/complete` | `completeGameRound` | Body：`{ roundNum, sessionId, planVersion, monsters }`；返回轮次结算结果 |
| GET | `/game/config/effective` | —（运营/客服排查用，暂未接入前端） | `gameMode?`（默认 `endless`）；返回平台→模式→用户合并后的生效配置与 `sources` 来源标注 |
| GET | `/game/config/char-types` | `getGameCharTypes` | `gameMode` |
| PUT | `/game/config/char-types` | `updateGameCharTypes` | Body：`{ gameMode, charTypes: string[] }` |
| POST | `/game/config` | `saveGameConfig` | Body：任意配置对象 |
| POST | `/game/state` | `updateGameState` | Body：`{ state: 'pause' \| 'resume' \| 'exit' }` |
| POST | `/game/params` | `adjustGameParams` | Body：任意 |
| POST | `/game/round-data` | `recordRoundData` | Body：轮次数据 |
| GET | `/game/export/{recordId}` | `exportGameData` | Query：`format`: `excel` \| `json` |

说明：

- `/game/config/char-types` 已持久化到 `game_char_type_configs`，按当前登录用户和游戏模式读取/更新。
- `/game/config/next-round` 已按游戏模式选择词源策略：无尽/限时模式基于易错字符与字符类型生成；词库模式会按 `customDictIds`、`systemDictIds` 从 `dictionary_words`、`system_dictionary_words` 抽词。
- 自定义词库抽词会校验词库归属，只允许当前登录用户使用自己的自定义词库。
- 难度参数读取 `model_init_params`、`model_constants`、`system_monster_commo_configs`，缺失配置时使用安全兜底值；统一经 `ModelConfigService` 按平台→模式→用户解析，`/game/config/effective` 可查看生效值及来源标注。
- `/game/records` 结算保存会同步维护 `user_daily_stats`、`user_model_params`、`user_model_adapt_logs`、`string_parents`，并在词库模式下按 `customDictIds` 回写 `dictionary_words` 练习指标。

---

## 6. 排行榜 `/leaderboard/*`

| 方法 | 路径 | 前端函数 | Query |
|------|------|----------|--------|
| GET | `/leaderboard` | `getLeaderboard` | `mode`（游戏模式）、`limit` |
| GET | `/leaderboard/my-rank` | `getUserRank` | `mode` |
| GET | `/leaderboard/period` | `getLeaderboardByPeriod` | `mode`、`period`: `total` \| `week` \| `month`、`limit` |
| GET | `/leaderboard/search` | `searchLeaderboard` | `keyword`、`mode` |
| GET | `/leaderboard/details` | `getLeaderboardDetails` | `userId`、`mode` |

游戏模式与后端约定一致，常见值含：`endless`、`dictionary`、`limit`（见准备页与类型定义）。

---

## 7. 字符统计 `/stats/character*`

| 方法 | 路径 | 前端函数 | 说明 |
|------|------|----------|------|
| POST | `/stats/character/batch` | `updateCharacterStat` / `updateCharacterStatsBatch` | Body：`{ updates: { charValue, isCorrect }[] }` |
| GET | `/stats/character` | `getUserCharacterStats` | 取当前登录人（不传 `userId`） |
| GET | `/stats/character/weak` | `getWeakCharacters` / `getMostErrorCharacters` | Query：`limit`（取当前登录人；注释：后端 weak 与错误次数排序可能共用） |

### 7.1 其他统计与分析

| 方法 | 路径 | 前端函数 | Query / 路径参数 |
|------|------|----------|------------------|
| GET | `/stats/typing-behavior/{userId}` | `analyzeTypingBehavior` | — |
| GET | `/stats/progress-trend` | `getProgressTrend` | `userId`、`period`: `week` \| `month` \| `year` |
| GET | `/stats/training-suggestions/{userId}` | `getTrainingSuggestions` | — |
| GET | `/stats/trend` | `getTrendData` | `userId`、`timeRange`: `all` \| `year` \| `month` \| `week` \| `3days`（趋势页将 `three-days` 映射为 `3days`） |
| GET | `/stats/speed-trend` | `getSpeedTrend` | 同上 |
| GET | `/stats/accuracy-trend` | `getAccuracyTrend` | 同上 |
| GET | `/stats/error-comparison` | `getErrorComparison` | `userId` |
| GET | `/stats/key-confusion` | `getTopKeyConfusions` | `userId`、`limit`（默认 5） |
| GET | `/stats/round-comparison` | `getRoundComparison` | `recordId`；仅本人对局，返回本局 vs 同模式历史均值/最佳 vs 同水平（准确率 ±5、近 30 天）玩家均值 |
| GET | `/stats/period-comparison` | `getPeriodComparison` | `userId`、`period`: `week` \| `month`；返回本期与上一等长周期的场次/均速/准确率/错字/最佳积分及 delta，非 `month` 一律按 `week` |
| GET | `/stats/training-pack` | `getTrainingPack` | `userId`；按最近 20 局与易错字符生成 3 节专项训练计划（BASELINE/ACCURACY/SPEED/CONSISTENCY），不写库；设置页可一键应用推荐配置并跳到准备页 |

---

## 8. 词库 `/dictionaries/*`

| 方法 | 路径 | 前端函数 | 说明 |
|------|------|----------|------|
| POST | `/dictionaries/custom` | `createCustomDictionary` | `multipart`：`name`、`description?`、`isPublic`、`file`；用户身份由 Bearer token 解析，不传 `userId` |
| GET | `/dictionaries/custom` | `getUserDictionaries` | 当前登录用户词库列表；用户身份由 Bearer token 解析，不传 `userId` |
| DELETE | `/dictionaries/custom/{dictionaryId}` | `deleteDictionary` | — |
| GET | `/dictionaries/system` | `getSystemDictionaries` | 系统词库（用户侧） |

---

## 9. 好友 `/friends/*`

| 方法 | 路径 | 前端函数 | Query / Body |
|------|------|----------|--------------|
| GET | `/friends` | `getFriendList` | — |
| GET | `/friends/search` | `searchUsers` | `keyword` |
| POST | `/friends/request` | `sendFriendRequest` | Query：`receiverId`，可选 `applyMessage`（最长 200 字） |
| PATCH | `/friends/request/{requestId}` | `handleFriendRequest` | Query：`status`: `accepted` \| `rejected`。只能由被申请人操作 |
| GET | `/friends/request` | `getFriendRequests` | 返回 `applyMessage` |
| GET | `/friends/blocked` | `getBlockedFriends` | 当前用户拉黑的人 |
| POST | `/friends/{friendId}/block` | `blockFriend` | 标为拉黑并记录拉黑方 |
| DELETE | `/friends/{friendId}/block` | `unblockFriend` | 只有拉黑方可以解除，恢复好友 |
| DELETE | `/friends/{friendId}` | `deleteFriend` | — |

---

## 10. 消息 `/messages/*`

| 方法 | 路径 | 前端函数 | Query / Body |
|------|------|----------|--------------|
| GET | `/messages/conversations` | `getConversations` | — |
| GET | `/messages/conversation/{conversationId}` | `getConversationMessages` | `page`、`size` |
| GET | `/messages` | `getMessagesByFriend` | `friendId`、`offset` 或 `beforeId` |
| POST | `/messages` | `sendMessage` / `sendGroupMessage` | JSON：`receiverId` 或 `groupId`（二选一）、`content`、`type`（`text` / `emoji` / `image` / `file`）、`clientMsgId`、`quoteMessageId?`、`mentionUserIds?`、`mentionAll?` |
| POST | `/messages/attachments` | `uploadAttachment` | `multipart` 字段 `file`。图片 5MB，pdf/txt/zip 10MB |
| GET | `/messages/attachments/{id}` | `downloadAttachment` | 仅发送方、接收方或上传者，返回文件流 |
| POST | `/messages/{messageId}/recall` | `recallMessage` | 发送方 2 分钟内撤回，同一 `clientMsgId` 的两行一起标记 |
| PATCH | `/messages/{messageId}/read` | `markMessageAsRead` | — |
| POST | `/messages/read-by-friend` | `markAsReadByFriend` | Query：`friendId`。接收方已读后，发送方那一行也变为已读 |
| GET | `/messages/unread-count` | `getUnreadCount` | — |
| GET | `/messages/system` | `getSystemMessages` | 合并系统私信、自助表情与系统通知，按发送时间倒序并确定性去重；通知项含 `notificationType` |
| POST | `/messages/system/read-all` | `markAllSystemMessagesAsRead` | 系统通知与自发自收系统私信全部已读，返回实际置读条数 |
| POST | `/messages/forward` | `forwardMessage` | JSON：`messageId`、`targetUserId` / `targetGroupId`（二选一） |
| GET | `/messages/search` | `searchMessages` | Query：`keyword`、`limit?` |
| GET | `/messages/conversation/{conversationId}/before` | `getConversationMessagesBefore` | Query：`beforeId?`、`limit` |
| POST | `/messages/conversation/{conversationId}/read` | `markConversationRead` | 整会话已读，清除未读与 @我 红点 |
| PATCH | `/messages/conversation/{conversationId}/mute` | `setConversationMute` | Body：`{ mute: boolean }` |
| GET | `/messages/conversation/{conversationId}/around` | `getAroundMessages` | Query：`messageId`、`before?`、`after?` |
| DELETE | `/messages/{messageId}` | — | 删除消息 |
| PATCH | `/messages/notifications/{notificationId}/read` | `markNotificationAsRead` | 通知标记已读 |

---

## 11. AI `/ai/*`

| 方法 | 路径 | 前端函数 | Body |
|------|------|----------|------|
| GET | `/ai/training-summary` | `getAiTrainingSummary` | 返回 `AiTrainingSummary`（供提示词注入） |
| POST | `/ai/chat` | `postAiChat` | `{ message, conversationId? }` → `AiChatResponse`；超出每日配额返回 429 |
| GET | `/ai/conversations` | `listAiConversations` | Query：`page`、`pageSize`；返回 `AiConversationPage` |
| GET | `/ai/conversations/{conversationId}/messages` | `listAiConversationMessages` | Query：`page`、`pageSize`；返回 `AiChatMessagePage` |
| DELETE | `/ai/conversations/{conversationId}` | `deleteAiConversation` | 删除本人会话及全部历史消息；不存在或非本人返回 404 |
| GET | `/ai/quota` | `getAiQuota` | 返回今日 AI 配额快照（次数/字符已用与剩余）；`limit<=0` 表示不限制 |

说明：路由 **`/ai-assistant`**（`AIAssistantPage`）中的 **`features/aichat/CoachChat`** 通过 **`postAiChat`** 调用后端 **`POST /ai/chat`**，与本文档一致。

---

## 12. 管理后台 `/admin/*`

以下均需 **管理员** 身份及有效 Bearer。当前后端由独立 `admin-svc` 提供聚合型 `/admin/**` 接口；`admin-svc` 不直接承载领域查询逻辑，而是按路径代理到各领域服务的 `/api/v1/internal/admin/**` 内部接口。列表类接口普遍返回 `{ items, total, page, pageSize }`（`AdminPageResult<T>` 只声明 `items/total`），用户与游戏记录等兼容前端旧结构返回 `{ users, total }`、`{ records, total }`。

**后台角色与权限点**（详见 `docs/architecture/security-baseline.md` §1.1）：

| 角色 | 可访问范围 | 说明 |
|------|------------|------|
| `admin` | 全部后台接口 | 唯一可调用 `PATCH /admin/users/{userId}/role` 分配角色的角色 |
| `platform_admin` | 平台管理域 | 用户与状态、系统参数、高级配置、操作日志、实验室 |
| `content_admin` | 内容运营域 | 系统词库、系统公告、怪物配置、游戏规则 |
| `data_admin` | 数据分析域 | 概览、记录、趋势、统计、排行与聊天/AI 数据，仅 GET |
| `support` | 平台管理域 · 用户只读 | 仅 `GET /admin/users*`；改状态、改角色、删除数据均返回 403 |
| `content_reviewer` | 内容运营域 · 只读 | 可查看词库、公告、怪物与规则；新建/修改/发布/删除均返回 403 |

授权按权限点（`resource.read` / `resource.write`）判定：数据域只读，角色分配与 API Key 签发/吊销仅超级管理员。跨分区或缺少权限点返回 **403**（`{ code: 403, msg: "当前角色无权访问「…」分区" }`）。

### 12.1 用户与游戏记录

| 方法 | 路径 | 前端函数 |
|------|------|----------|
| GET | `/admin/users` | `adminGetUsers` |
| PATCH | `/admin/users/{userId}/role` | `adminUpdateUserRole` |
| DELETE | `/admin/users/{userId}/game-data` | `adminDeleteUserGameData` |
| GET | `/admin/game-records` | `adminGetGameRecords` |
| PATCH | `/admin/game-records/{recordId}` | `adminUpdateGameRecord` |
| DELETE | `/admin/game-records/{recordId}` | `adminDeleteGameRecord` |

### 12.2 系统数据与配置

| 方法 | 路径 | 前端函数 |
|------|------|----------|
| GET | `/admin/system-params` | `adminGetSystemParams` |
| GET | `/admin/system-dictionaries` | `adminGetSystemDictionaries` |
| GET | `/admin/system-dictionary-words` | `adminGetSystemDictionaryWords` |
| GET | `/admin/custom-dictionaries` | `adminGetCustomDictionaries` |
| GET | `/admin/custom-dictionary-words` | `adminGetCustomDictionaryWords` |
| GET | `/admin/system-monster-type-configs` | `adminGetSystemMonsterTypeConfigs` |
| GET | `/admin/system-monster-common-configs` | `adminGetSystemMonsterCommonConfigs` |
| GET | `/admin/leaderboard-entries` | `adminGetLeaderboardEntries` |
| GET | `/admin/character-stats` | `adminGetCharacterStats` |
| GET | `/admin/user-daily-stats` | `adminGetUserDailyStats` |
| GET | `/admin/user-info-snapshots` | `adminGetUserInfoSnapshots` |
| GET | `/admin/model-constants` | 管理模型常量 |
| PATCH | `/admin/model-constants/{id}` | 更新模型常量 |
| GET | `/admin/model-init-params` | 管理模型初始参数 |
| GET | `/admin/model-init-params/mode/{gameMode}` | 按模式查询模型初始参数 |
| PATCH | `/admin/model-init-params/{id}` | 更新模型初始参数 |
| GET | `/admin/game-mode-configs` | 管理游戏模式配置 |
| PATCH | `/admin/game-mode-configs/{id}` | 更新游戏模式配置 |

### 12.3 社交与通知（只读列表）

| 方法 | 路径 | 前端函数 |
|------|------|----------|
| GET | `/admin/friend-relations` | `adminGetFriendRelations` |
| GET | `/admin/user-conversations` | `adminGetUserConversations` |
| GET | `/admin/friend-chat-messages` | `adminGetFriendChatMessages` |
| GET | `/admin/system-notifications` | `adminGetSystemNotifications` |

### 12.4 用户个性化与怪物数据

| 方法 | 路径 | 前端函数 |
|------|------|----------|
| GET | `/admin/user-app-configs` | `adminGetUserAppConfigs` |
| GET | `/admin/user-game-mode-configs` | `adminGetUserGameModeConfigs` |
| GET | `/admin/user-monster-configs` | `adminGetUserMonsterConfigs` |
| GET | `/admin/user-model-params` | `adminGetUserModelParams` |
| GET | `/admin/monster-data` | `adminGetMonsterData` |
| GET | `/admin/string-parents` | `adminGetStringParents` |

### 12.5 AI 与会话审计

| 方法 | 路径 | 前端函数 |
|------|------|----------|
| GET | `/admin/ai-conversations` | `adminGetAiConversations` |
| GET | `/admin/ai-chat-messages` | `adminGetAiChatMessages` |
| GET | `/admin/ai-usage?days=7` | `adminGetAiUsage`（按自然日+供应商+模型聚合调用/token/预估费用；days 夹到 1–90，数据域只读） |

**AI 用量口径**：费用按 ai-svc `ai.llm.pricing.<provider>`（元/百万 token）预估，不是供应商账单；供应商未返回 usage 或单价未配置/为 0 时 `estimatedCost` 为 `null`，由前端显示「用量未知 / 未定价」，不会写成 0 元。`servedCalls < calls` 表示有请求降级为兜底文案。

### 12.6 自适应难度（Dₜ）日志与趋势

| 方法 | 路径 | 前端函数 |
|------|------|----------|
| GET | `/admin/user-model-adapt-logs` | `adminGetUserModelAdaptLogs` |
| GET | `/admin/user-model-adapt-logs/trend` | `adminGetAdaptLogsTrend` |

### 12.7 怪物与规则配置（管理页）

| 方法 | 路径 | 前端函数 |
|------|------|----------|
| GET | `/admin/monster-configs` | `getMonsterConfigs` |
| PATCH | `/admin/monster-configs/{type}` | `updateMonsterConfig` |
| GET | `/admin/character-rules` | `adminGetRules('character-rules')`（遗留只读，写入返回 409） |
| GET | `/admin/movement-rules` | `adminGetRules('movement-rules')`（遗留只读；实际边界读怪物公共配置） |
| GET | `/admin/difficulty-params` | `adminGetRules('difficulty-params')`（遗留只读；难度以规则引擎发布版本为准） |
| GET | `/admin/game-rules/{key}` | `adminGetGameRule` |
| PUT | `/admin/game-rules/{key}` | `adminSaveGameRuleDraft` |
| POST | `/admin/game-rules/{key}/publish` | `adminPublishGameRule` |
| POST | `/admin/game-rules/{key}/rollback` | `adminRollbackGameRule`（回滚到指定历史版本） |
| GET | `/admin/game-rules/{key}/versions` | `adminGetGameRuleVersions`（含 `grayPercent`/`grayUserIds`） |
| PUT | `/admin/game-rules/{key}/gray` | `adminSetGameRuleGray`（草稿版本按比例/白名单灰度） |
| DELETE | `/admin/game-rules/{key}/gray` | `adminClearGameRuleGray` |
| POST | `/admin/game-rules/simulate` | `adminSimulateGameRule`（可传 `payload` 或 `version` 回放） |

### 12.8 配置模板（已下线）

`config_template` 无运行时消费方，且内容重复已废弃的遗留规则项，前后端入口已于 2026-12-11 移除；数据库表暂留，确认无外部读取后单独迁移删除。

分页参数在各函数中多为 `page`、`pageSize`，部分接口另有筛选字段（与各服务文件中 `params` 类型一致）。

---

## 12.1 群体智能实验室 `/lab/*`

无需登录：

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/lab/algorithms` | 已启用算法。目前有 `boids`、`pso`、`ant-colony`、`genetic` |
| GET | `/lab/presets` | 系统预设和公开预设，查询参数 `algorithmId` |

需要登录：

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/lab/presets/mine` | 当前用户预设 |
| POST | `/lab/presets` | `{ algorithmId, name, params, isPublic }`，服务端校验参数区间 |
| PUT | `/lab/presets/{id}` | 只能改自己的预设 |
| DELETE | `/lab/presets/{id}` | 只能删自己的预设 |

后台（管理员，经 admin-svc 代理）：

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/admin/lab/algorithms` | 全部算法 |
| PUT | `/admin/lab/algorithms/{id}` | 启停、排序、默认参数 |
| GET | `/admin/lab/presets` | 系统预设 |
| POST | `/admin/lab/presets` | 新建系统预设 |
| DELETE | `/admin/lab/presets/{id}` | 删除系统预设 |

表结构：`typingGame/DB/typing_word_game.sql`（lab 三张表已包含）。

## 13. 个人数据导出 `/export/*`

| 方法 | 路径 | 前端函数 | 说明 |
|------|------|----------|------|
| GET | `/export/my-data` | `downloadMyData` | Query：`format`: `json` \| `csv`（默认 `json`）。需 Bearer；导出主体只取登录态，不接受 `userId`。返回附件流：JSON 为 `application/json;charset=UTF-8`（`schemaVersion=1`，含 `profile`、`records`、`charStats`，对局上限 5000）；CSV 为 `text/csv;charset=UTF-8`（UTF-8 BOM + 固定表头 `recordId,gameMode,totalChars,correctChars,errorCount,avgSpeed,peakSpeed,avgAccuracy,peakAccuracy,totalScore,roundNum,gameDuration,playedAt`）。非法格式 400、未登录 401。 |

---

## 14. 开放读 API `/open/*`（API Key）

供第三方只读集成使用，不依赖用户登录态。调用方在请求头携带 `X-API-Key`；网关 `OpenApiKeyFilter` 统一校验后转发，**明文密钥不会透传给下游服务**。面向集成方的独立说明页为 `/developers/open-api`（公开，无需登录），与本节保持同步。

| 方法 | 路径 | 所需 scope | 说明 |
|------|------|-----------|------|
| GET | `/open/leaderboard` | `leaderboard:read` | 排行榜只读。Query：`mode`（`endless`/`dictionary`/`limit`，默认 `endless`）、`period`（`total`/`week`/`month`，默认 `total`）、`limit`（1–100，默认 50，越界自动收敛） |
| GET | `/open/dictionaries` | `dictionary:read` | 系统词库目录（含公开下载地址）；不包含任何用户自定义词库 |

**错误语义**：缺少/无效/过期/已吊销密钥 → 401；scope 不足 → 403；未登记的开放路径 → 404；单密钥频率超限或当日配额用尽 → 429；鉴权服务（auth-svc）不可用 → 503（fail-closed，不放行）。

**密钥管理**（管理后台「开放 API Key」页签；平台域可查看，签发/吊销仅超级管理员）：

| 方法 | 路径 | 说明 |
|------|------|------|
| GET | `/admin/api-keys?userId=&page=&pageSize=` | 按归属用户分页查看（仅前缀与状态，无明文/哈希）；每项含 `scopes`、`dailyQuota`（0=不限）、`todayCalls`、`last7dCalls`（近 7 天含今日） |
| POST | `/admin/api-keys` | Body：`{userId, name, scopes?, expireDays?, dailyQuota?}`；`scopes` 为空授予全部范围，`expireDays` 为空表示长期有效，`dailyQuota` 为空或 0 表示不限额；响应 `plainKey` **只出现一次** |
| DELETE | `/admin/api-keys/{id}` | 吊销（幂等，置状态为 0，不物理删除） |
| GET | `/admin/api-keys/{id}/usage?days=7` | 按自然日返回最近 N 天调用量（`days` 默认 7、最大 30），每项 `{date, calls}`；密钥不存在返回 404 |

密钥格式为 `kd_` + 32 字节安全随机数（base64url），服务端仅保存 SHA-256 哈希与前 10 字符前缀。吊销后最长 0 秒生效（网关每次请求实时校验，无缓存）。

调用量由 auth-svc 在校验通过后写入 Redis（`openapi:usage:<keyId>:<yyyy-MM-dd>`，按 Asia/Shanghai 自然日，保留 8 天）。统计只是运营观测：Redis 故障时计数降级为 0，不影响开放接口可用性；无效/吊销/过期的密钥调用不计入。

**限流与配额**：网关对开放接口按密钥 SHA-256 摘要做固定窗口限流（默认 20 次/秒，`OPEN_API_PER_SECOND` 可调），超限直接 429，且不会调用 auth-svc、不消耗每日配额；密钥创建时可通过 `dailyQuota` 配置每日上限（0 或空为不限），auth-svc 用 Redis Lua 原子「先判断后自增」，配额用尽返回 429 且不刷新最近使用时间。Redis 故障时两者均放行（fail-open）并告警。

---

## 15. 微服务路由映射

前端所有请求通过 API Gateway（`http://localhost:8080`）统一入口，按路径前缀路由到对应微服务：

| 路径前缀 | 目标微服务 | 端口 |
|----------|-----------|------|
| `/api/v1/auth/*` | auth-svc | 8088 |
| `/api/v1/workbench/*` | auth-svc | 8088 |
| `/api/v1/user/*` | user-svc | 8081 |
| `/api/v1/profiles/*` | user-svc | 8081 |
| `/api/v1/friends/*` | user-svc | 8081 |
| `/api/v1/messages/*` | chat-svc | 8084 |
| `/api/v1/leaderboard/*` | game-core-svc | 8082 |
| `/api/v1/game/*` | game-core-svc | 8082 |
| `/api/v1/stats/*` | game-core-svc | 8082 |
| `/api/v1/export/*` | game-core-svc | 8082 |
| `/api/v1/model/*` | game-core-svc | 8082 |
| `/api/v1/dictionary/*` | dict-svc | 8087（兼容历史路径） |
| `/api/v1/dictionaries/*` | dict-svc | 8087 |
| `/api/v1/ai/*` | ai-svc | 8083 |
| `/api/v1/admin/*` | admin-svc | 8085（代理到各服务 `/internal/admin/*`） |
| `/api/v1/lab/*` | lab-svc | 8086 |
| `/api/v1/open/leaderboard/*` | game-core-svc | 8082（必须携带 `X-API-Key`，由网关校验） |
| `/api/v1/open/dictionaries/*` | dict-svc | 8087（必须携带 `X-API-Key`，由网关校验） |

---

## 16. 前端封装索引

所有上述 REST 调用均通过 **`apiClient`** 发起；新增接口时请同步修改对应服务文件与本文件。

服务文件入口：`src/services/`（按后端域拆分，唯一 HTTP 封装层）

---

## 17. 修订说明

- 前端数据面已统一为 **Java `/api/v1`**，不再使用 Supabase 客户端。
- API 服务层已按业务域拆分为多个文件，替代原单一 `api.ts`。
- 后端已迁移至微服务架构，前端通过 API Gateway 统一访问各微服务。
- `/admin/**` 已独立到 `admin-svc`，并通过内部 API 调用领域服务；各领域服务内部管理接口已按 Controller → InternalAdminService 分层，内部管理 Service 已去除直接 `EntityManager` 查询，改为 Repository-backed 实现。
- 若后端路径或字段与表内不符，以运行中的 Java API 为准，并建议同时更正对应服务文件与本文件。
- 新增个人数据导出 `GET /api/v1/export/my-data`（JSON/CSV，登录态鉴权，JSON `schemaVersion=1`），前端封装在 `src/services/export.ts`。
- 新增跨周期对比 `GET /api/v1/stats/period-comparison`（本周/本月 vs 上一等长周期），前端封装 `getPeriodComparison`，趋势页新增「周期对比」区块。
- 新增专项训练包 `GET /api/v1/stats/training-pack`（3 节确定性计划），设置页新增「专项训练包」区块，可一键应用推荐配置并跳到准备页（`?dict=recommend`）。
- 新增 AI 每日配额（Redis 按用户+自然日计数，默认 50 次 / 20000 字符，`GET /api/v1/ai/quota` 可查剩余；超限 `POST /api/v1/ai/chat` 返回 429，Redis 故障放行）。
- 新增开放读 API 与 API Key：第三方以 `X-API-Key` 访问 `/api/v1/open/leaderboard`、`/api/v1/open/dictionaries`，网关统一校验（scope 见 §14）；管理后台「开放 API Key」页签签发/吊销，明文仅创建时返回一次。
- 新增开放 API 调用量统计：列表返回今日/近 7 天调用量，`GET /admin/api-keys/{id}/usage` 提供按日明细；计数存 Redis 并降级容错（见 §14）。
- 统一分页与错误码契约（见 §1.5）：后端 `PageResponse<T>` / `ErrorCode`，前端 `PageResult<T>`；AI 会话/消息分页改为统一契约（JSON 字段不变），管理端分页补充 `page/pageSize`。

**文档更新**：2026-12-11
