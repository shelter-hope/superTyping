# 隐私与数据保留策略

> 状态：现状 + 待执行项。适用版本：`master`（2026-12）。
> 本文回答三件事：**收集了哪些个人数据、保留多久、用户能行使哪些权利**。
> 标注「已实现」的以代码/配置为证据；标注「待实现」的是当前缺口，不得在对外隐私政策中声称已经支持。

## 1. 个人数据清单

| 数据类别 | 具体字段 / 内容 | 归属表 | 所属服务 | 用途 |
|----------|-----------------|--------|----------|------|
| 账号标识 | `username`、`nickname`、`signature`、`avatar` | `user_info` | user-svc | 登录展示与个人主页 |
| 登录凭证 | `password_hash`（BCrypt）、`create_time`、`update_time` | `auth_credential` | auth-svc | 认证 |
| 登录行为 | `last_login_time`、失败次数（Redis，15 分钟冷却） | `user_info`、Redis | user-svc / auth-svc | 安全与锁定 |
| 对局数据 | 模式、分数、速度、准确率、时长、怪物与轮次 | `game_record`、`game_session`、`game_round`、`monster_attempt` | game-core-svc | 训练记录与复盘 |
| 学习画像 | 字符统计、键位混淆、模型参数与自适应日志 | `character_stats`、`key_confusion`、`user_model_params`、`user_model_adapt_logs` | game-core-svc | 自适应出题与训练建议 |
| 汇总统计 | 每日场次、均速、准确率、峰值 | `user_daily_stats`、`user_info` | user-svc | 趋势与目标进度 |
| 训练目标与配置 | 目标值、周期、应用/模式/怪物配置 | `training_goal`、`user_app_configs`、`user_game_mode_configs`、`user_monster_configs` | user-svc / game-core-svc | 个性化设置 |
| 社交关系 | 好友关系、拉黑 | `friend_relation` | user-svc | 好友与 IM |
| 聊天内容 | 私聊消息、群聊、群成员、贴纸、附件元数据与文件 | `friend_chat_message`、`chat_group`、`chat_group_member`、`chat_attachment`、`user_sticker` | chat-svc | 即时通讯 |
| 通知 | 系统通知、已读状态 | `system_notification` | chat-svc | 消息中心 |
| AI 对话 | 会话标题、消息正文、训练摘要 | `ai_conversation`、`ai_chat_message` | ai-svc | AI 教练 |
| 词库内容 | 自定义词库名、词条、导入文件 | 自定义词库表、`/app/uploads` 词库文件 | dict-svc | 自定义训练 |
| API 凭据 | 名称、前缀、SHA-256 哈希、scope、调用计数 | `api_key`、Redis 计数 | auth-svc | 开放读 API |
| 运营日志 | 管理员操作、请求路径、脱敏后的请求体/查询串 | `admin_operation_log` | admin-svc | 审计 |
| 运行日志 | 请求日志、traceId、错误堆栈 | Docker json-file、Loki | 全服务 | 排障 |

不收集：身份证件、支付信息、精确定位、通讯录、设备唯一标识。仓库内无邮件/短信/OAuth 能力，也没有第三方分析 SDK。

## 2. 保留期限

自动清理已实现，但**默认关闭且默认 dry-run**；只有显式配置 `RETENTION_CLEANUP_ENABLED=true` 且 `RETENTION_CLEANUP_DRY_RUN=false` 才会真正删除。上线前应先在 staging 以 dry-run 观察日志中的影响行数。日志与备份的期限已由现有配置决定（事实）。

| 数据 | 建议保留 | 当前实现 |
|------|----------|----------|
| 账号与登录凭证 | 账号存续期间；注销后立即清理 | **已实现**：`DELETE /api/v1/auth/account` 同步清理凭证与业务数据 |
| 对局明细与轮次 | 24 个月；之后仅保留汇总统计 | **已实现**（默认关闭）：game-core-svc 清理 `game_session`/`game_round`/`monster_attempt`/`monster_parent_relation` 与 `game_record`，默认 730 天 |
| 学习画像（字符统计/混淆/模型） | 24 个月，随明细一并清理 | **部分实现**：`user_model_adapt_logs` 默认 730 天；`character_stats`/`key_confusion`/`user_model_params` 为聚合画像，暂不删除 |
| 聊天消息与附件 | 12 个月 | **已实现**（默认关闭）：chat-svc 清理消息、附件文件与元数据，默认 365 天；顺带清理会话最近消息引用 |
| AI 会话 | 6 个月 | **已实现**（默认关闭）：ai-svc 按会话最后活动时间清理消息与会话，默认 180 天 |
| 通知 | 3 个月 | **已实现**（默认关闭）：chat-svc 清理 `system_notification`，默认 90 天 |
| 管理操作日志 | 12 个月 | **已实现**（默认关闭）：admin-svc 清理 `admin_operation_log`，默认 365 天 |
| 应用运行日志 | Loki 7 天；容器日志 10MB×5 轮转 | 已实现（`deploy/observability/loki-config.yml`、compose `logging`） |
| 数据库备份 | 7 日 + 4 周 + 6 月 | 已写入 [备份手册](../guides/backup-and-recovery.md) §2，按合规要求调整 |
| API Key 调用计数 | 8 天（Redis TTL） | 已实现（`ApiKeyUsageTracker`） |
| JWT 吊销记录 | 与 token 剩余有效期一致 | 已实现（Redis TTL） |

## 3. 用户权利与当前能力

| 权利 | 当前支持 | 说明 |
|------|----------|------|
| 查询/导出个人数据 | **已实现** | `GET /api/v1/export/my-data?format=json\|csv`，只取登录态，JSON `schemaVersion=1`，最多 5000 条对局；档案页有导出入口 |
| 更正资料 | **已实现** | 昵称、签名、头像、密码修改 |
| 删除账号与数据 | **已实现** | 设置页「注销账号」：重输密码 + 用户名确认后，auth-svc 编排清理 user/game/chat/ai/dict 数据并匿名化 admin 审计日志、删除凭证与 API Key、吊销全部令牌；清理失败返回 503 可重试 |
| 撤回 AI 数据使用 | **部分实现** | 已支持单会话删除（`DELETE /api/v1/ai/conversations/{id}`，仅本人，级联删除历史消息）；供应商侧撤回与按消息删除未实现；AI 内容可能发送给外部供应商 |
| 拒绝个性化训练 | **部分** | 可切换为词库/限时模式，自适应模型仍记录统计 |

## 4. 第三方数据流向

| 接收方 | 数据 | 触发条件 | 控制措施 |
|--------|------|----------|----------|
| AI 供应商（Coze / OpenAI 兼容） | 用户提问、训练摘要、最近 20 局统计片段 | 用户主动使用 AI 教练且配置了密钥 | 每日次数/字符配额；输入长度限制与违禁词拒绝；输出违禁词掩码；日志不记录对话原文 |
| 无其他外部分析/广告 SDK | — | — | 前端未接入第三方统计 |

注意：外部 AI 供应商的数据保留与训练策略由其条款决定，接入前需完成合规评估；未配置密钥时 AI 接口返回降级提示，不发送任何数据。

## 5. 安全措施（与个人数据相关）

- 口令 BCrypt 哈希存储，JWT 吊销走 Redis；登录失败 5 次锁定 15 分钟。
- 后台操作日志对密码、token 等字段脱敏（见 [安全基线](security-baseline.md)）。
- 网关对含 `/internal/` 的路径一律 404，服务间接口不对外暴露。
- 上传文件受扩展名/MIME/大小白名单与路径越界防护（`libs/kernel` `FilePolicy`）。
- 生产要求：Nacos 鉴权开启、数据库/Redis 强口令、JWT 密钥随机且不入库、服务端口只开内网。

## 6. 缺口与后续任务

1. **账号注销**（已完成）：`DELETE /api/v1/auth/account` + 各服务幂等内部删除接口，覆盖 user/auth/game/chat/ai/dict/admin；聊天消息在对方会话中匿名化，后台审计日志仅脱敏操作人；上线前仍需补对外的隐私政策文本。
2. **自动清理任务**（已完成，默认关闭）：game-core/chat/ai/admin 各自提供 `RetentionCleanupJob`（`@ConditionalOnProperty(retention.cleanup.enabled=true)`），默认 dry-run 只打印影响行数；启用方式与运维步骤见 [运营手册](../guides/operations-manual.md) §6.7。学习画像的聚合表（字符统计/混淆/模型参数）仍保留，如需随明细清理需另行评估重算成本。
3. **隐私政策与用户协议**（P1）：对外页面已上线（`app-64/src/pages/LegalPage.tsx`，路由 `/legal/privacy`、`/legal/terms`），内容按本文口径覆盖收集范围、用途、第三方共享、保留期限与用户权利；对外发布前仍须由业务/法务确认并补充正式联系方式，本文不能替代对外文本。
4. **数据保留开关**（已完成）：保留期限与开关均通过 `retention.cleanup.*` 配置项注入（环境变量 `RETENTION_CLEANUP_*`），四个服务默认关闭 + dry-run，不硬编码。
5. **未成年人合规**（P2）：若面向学生群体，需评估监护人同意与内容分级。
6. **恢复演练中的删除验证**（P2）：确认备份恢复不会把已删除用户数据带回生产，恢复演练需包含该断言。
