# 键域（KeyDom）运营手册

> 状态：现状。适用版本：`master`（2026-12）。面向部署、值班与运营人员。
> 备份、容灾与回滚的完整步骤见 [备份/容灾/回滚手册](backup-and-recovery.md)；安全基线见 [security-baseline.md](../architecture/security-baseline.md)。

## 1. 系统边界

| 组件 | 端口 | 数据归属 | 说明 |
|------|------|----------|------|
| `api-gateway` | 8080 | 无 | 统一入口；`/internal/` 路径一律 404 |
| `auth-svc` | 8088 | `typing_game_auth` | 登录凭证、JWT 签发/刷新/吊销、IM 与应用票据 |
| `user-svc` | 8081 | `typing_game_user` | 用户资料、每日统计、训练目标、好友关系 |
| `game-core-svc` | 8082 | `typing_game_game` | 对局、结算、统计、自适应、怪物、排行榜、个人导出 |
| `ai-svc` | 8083 | `typing_game_ai` | AI 会话、训练摘要 |
| `chat-svc` | 8084 | `typing_game_chat` | 消息、通知、IM |
| `admin-svc` | 8085 | `typing_game_admin` | 后台聚合/代理，不承载领域规则 |
| `dict-svc` | 8087 | `typing_game_dict` | 系统/自定义词库与词条 |
| `lab-svc` | 8086 | `typing_game_lab` | **实验能力**，默认不启动 |
| `civ-svc` | 8089 | `typing_game_civ` | 独立子产品，`--profile civ` |
| MySQL 8.0 | 3306 | 9 个 schema | 唯一持久化事实源 |
| Redis 7.2 | 6379 | 无持久业务数据 | JWT 吊销、IM WS 票据、在线状态、限流计数与好友事件（均带 TTL，可重建） |
| Nacos 2.3 | 8848 | 注册数据 | 本地栈关闭鉴权，生产必须开启 |

规则：一张表只有一个服务写入；跨服务读只走 `/api/v1/internal/**`；网关对含 `/internal/` 的路径返回 404。

## 2. 环境与密钥

- 依赖：JDK 22、Maven 3.9+、Docker / Docker Compose、Node 20+ 与 pnpm（仅前端）。
- 关键变量（Compose 内已给默认值，生产必须覆盖）：

| 变量 | 用途 | 生产要求 |
|------|------|----------|
| `MYSQL_ROOT_PASSWORD` | MySQL root 口令 | 必须改为强口令 |
| `REDIS_PASSWORD` | Redis 口令 | 必须改为强口令 |
| `JWT_SECRET` | JWT 签名密钥 | 必须替换为随机值；泄露时立即轮换 |
| `AI_LLM_PROVIDER` / `AI_LLM_FALLBACK_PROVIDERS` | AI 首选/备用供应商 | 按合同配置，保持降级链 |
| `AI_DAILY_MESSAGE_LIMIT` / `AI_DAILY_CHAR_LIMIT` | 单用户每日 AI 对话次数/字符额度 | 默认 50 次 / 20000 字符；`<=0` 表示不限制，按成本调整 |
| `AI_SAFETY_BLOCKED_WORDS` / `AI_SAFETY_MAX_INPUT_CHARS` / `AI_SAFETY_MASK` | AI 内容安全：违禁词（逗号分隔）、输入长度上限、输出掩码 | 违禁词按合规清单维护；留空表示只限制长度；掩码默认 `***` |
| `AI_MODERATION_ENABLED` / `AI_MODERATION_URL` / `AI_MODERATION_API_KEY` | 外部内容审核（本地关键词通过后调用） | 默认关闭；启用时 URL 必填，契约 `POST {text}` → `{allowed, reason}` |
| `AI_MODERATION_FAIL_OPEN` / `AI_MODERATION_TIMEOUT_MS` | 审核服务异常策略/超时 | 默认 `false`（拒绝）与 1500ms；fail-open 仅限演练 |
| `AI_OPENAI_BASE_URL` / `AI_OPENAI_API_KEY` / `AI_OPENAI_MODEL` | OpenAI 兼容供应商 | 密钥只放环境变量，禁止入库 |
| `AI_COZE_*` | Coze 工作流 | 同上 |

> 生产还应开启 Nacos 鉴权，并为每个服务配置 `spring.cloud.nacos.discovery.username/password`。

## 3. 日常启停

```bash
cd typingGame
docker compose up -d --build          # 默认栈：网关 + 7 个核心服务 + MySQL/Redis/Nacos
docker compose ps
pwsh ./deploy/smoke.ps1               # 冒烟：健康检查 + 核心链路 + 内部路径 404

docker compose stop <service>         # 单服务停机
docker compose up -d <service>        # 单服务恢复
docker compose logs -f --tail=200 <service>
```

实验能力与独立子产品按需开启：

```bash
docker compose --profile lab up -d lab-svc
docker compose --profile civ up -d civ-svc
pwsh ./deploy/smoke.ps1 -IncludeLab   # 同时检查实验服务
```

## 4. 发布流程

完整的多环境部署、镜像发布与回滚步骤见 [多环境部署与发布手册](deploy-and-release.md)。要点：

1. **构建**：`cd typingGame && mvn -o test`；前端 `cd app-64 && pnpm test && pnpm run build`。
2. **迁移校验**（改了数据库或部署配置时）：`pwsh ./deploy/verify-migrations.ps1`，要求空库执行 V1/V2 后表数量与脚本一致、无跨 schema 外键。
3. **镜像**：发布镜像由 `.github/workflows/release.yml` 构建并推送 GHCR（`ghcr.io/<owner>/<service>:<版本>`）；本地栈仍用 `docker compose build`（`IMAGE_TAG=local`）。
4. **发布**：staging/prod 使用 `docker compose --env-file .env.prod pull` + `up -d --no-deps <service>` 逐个更新，先下游后网关；每次更新后看健康与错误率。
5. **验收**：跑 `smoke.ps1`，按 [验收用例集](acceptance-cases.md) 抽测登录、对局结算、导出、后台权限。
6. **回滚**：把 `IMAGE_TAG` 指回上一个已验证版本并重建对应服务；数据库变更优先前向修复，破坏性变更才走恢复（见 [备份/容灾/回滚手册](backup-and-recovery.md) §4）。

变更分级：

| 级别 | 示例 | 要求 |
|------|------|------|
| 低 | 文案、前端样式 | 常规构建 + 冒烟 |
| 中 | 接口新增、规则参数、AI 供应商 | 单测 + 冒烟 + 回归对应页面 |
| 高 | 表结构、鉴权、网关路由、角色策略 | 迁移校验 + 备份 + 变更窗口 + 双人复核 |

## 5. 监控与巡检

- 健康：各服务 `GET /<svc>/actuator/health`；网关 `GET /actuator/health`。
- 指标：各服务 `/actuator/prometheus`；可选 `docker compose --profile observability up -d`，Prometheus `http://localhost:9090`、Grafana `http://localhost:3000`。
- 看板：Grafana 自动装配「键域（KeyDom）运维总览」（服务存活、5xx 速率、P95、JVM 堆、网关 429、错误日志）。
- 已有告警规则：`ServiceDown`、`HighHttp5xxRate`、`HighLatencyP95`、`GatewayRateLimitSpike`、`JvmHeapHigh`（见 `deploy/observability/alerts.yml`）。
- 日志：网关为每个请求生成/透传 `X-Trace-Id`，各服务写入 MDC 并在日志级别列输出 `[trace:...]`；排障时用响应头或前端 Network 里的 `X-Trace-Id` 在 Grafana Loki 中跨服务检索同一请求。中央日志栈为 Loki + Promtail（保留 7 天），应用 stdout 由 Docker 按 10MB×5 轮转；详见 `typingGame/docs/observability.md` §2。
- 临时调级：`POST /<svc>/actuator/loggers/<logger>`（`configuredLevel`），排查完恢复原级别。
- 日巡检：服务健康、5xx 比例、P95 延迟、磁盘余量、备份任务成功、AI 错误率。
- 周巡检：慢查询与表增长、账号与角色变更、词库/通知内容、证书与密钥到期。

## 6. 运营操作

### 6.1 账号与角色

- 超级管理员：`admin`，可访问全部分区，只有它能分配角色。
- 三域管理员：`platform_admin` / `content_admin` / `data_admin`，分别进入平台、内容、数据分区；数据域默认只读。
- 只读角色：`support`（客服）仅可查询用户资料，`content_reviewer`（内容审核）仅可查看词库/公告/怪物/规则；两者不能执行写操作。
- 授权按权限点（资源读写）判定；新增后台接口时需在 `AdminPermission` 与 `AdminDomainPolicy` 登记权限点，未登记路径按平台配置权限兜底。
- 新账号通过注册创建；后台「用户管理」可禁用、改角色。角色变更会写操作日志。
- 首次登录强制改密：仍使用种子默认口令的账号登录后只能访问设置页与改密接口，其余业务请求返回 403；改密成功后自动退出，需用新密码重新登录。运维排查时先确认 `auth_credential.must_change_password` 是否为 1。
- 定期清理测试账号与离职人员；共享环境禁止保留默认密码。

### 6.2 游戏规则灰度与回滚

1. 后台「游戏规则」查看 `difficulty` / `genetic` 当前 active 版本。
2. 新版本先 `simulate` 按版本回放，确认难度曲线与怪物数量合理。
3. 设置灰度：按用户白名单或稳定取模百分比放量；未命中用户回落 active。
4. 观察 5xx、结算成功率、难度分布后再全量发布。
5. 异常时回滚到上一版本，或关闭灰度；结算写入的 `difficulty_before/after` 可用于复盘。
6. 多实例：发布/灰度/回滚会在事务提交后经 Redis 频道 `game:rule-config:invalidate` 广播，其他实例收到后只失效本地缓存、下一次读取回源；Redis 不可用时广播只告警，当前实例仍立即生效，待 Redis 恢复后在后台点「刷新规则缓存」或重启实例收敛。排查「某台机器规则仍旧」时先确认该实例日志无 `rule invalidation broadcast failed`。

### 6.3 词库与内容

- 系统词库/词条由内容管理员维护；自定义词库属于用户，不要跨账号修改。
- 导入文件受扩展名、MIME、大小限制；失败先看客户端提示与服务端日志。
- 系统通知在后台发布，支持定向与全量；发布前确认文案与生效时间。

### 6.4 AI 供应商切换

- 修改 `AI_LLM_PROVIDER` 指定首选，`AI_LLM_FALLBACK_PROVIDERS` 指定备用顺序；切换不需要改代码。
- 全部不可用时返回统一降级文案，不影响对局与统计。
- 每日配额按 `Asia/Shanghai` 自然日在 Redis 计数（键 `ai:quota:<userId>:<yyyyMMdd>:messages|chars`，次日 0 点过期），超限返回 429；Redis 故障时放行并告警，不阻断对话。
- 配额默认 50 次 / 20000 字符，可用 `AI_DAILY_MESSAGE_LIMIT` / `AI_DAILY_CHAR_LIMIT` 调整（`<=0` 关闭限制）；前端 AI 页展示今日剩余额度。
- 内容安全兜底：输入超过 `AI_SAFETY_MAX_INPUT_CHARS`（默认 4000）或命中 `AI_SAFETY_BLOCKED_WORDS` 时直接拒绝且不消耗配额；模型输出命中违禁词替换为 `AI_SAFETY_MASK`（默认 `***`），日志只记录命中事实与 `userId/conversationId`，不记录原文。`AI_SAFETY_ENABLED=false` 可整体关闭（仅限排障，生产保持开启）。
- 关键词过滤是低成本兜底，不能替代合规审核。外部审核已内置适配：设置 `AI_MODERATION_ENABLED=true` 且提供 `AI_MODERATION_URL` 后，本地关键词过滤通过才会调用外部审核（`POST {text}` → `{allowed, reason}`，API Key 走 `Authorization: Bearer`）；`AI_MODERATION_FAIL_OPEN=false`（默认）表示审核超时/5xx/空响应一律按拒绝处理，仅演练环境可临时置 `true` 放行并观察日志「外部内容审核调用失败」。`AI_SAFETY_ENABLED=false` 会同时关闭本地过滤与外部审核，仅限排障。
- 外部审核超时独立配置 `AI_MODERATION_TIMEOUT_MS`（默认 1500ms），与模型调用超时解耦；拒绝日志只记录文本长度，不记录原文和密钥。
- 关注配额与费用；密钥轮换后重启 `ai-svc`。

### 6.5 开放读 API Key

- 入口：后台「开放 API Key」页签（平台管理分区）。平台管理员可查看，只有超级管理员能签发/吊销。
- 流程：输入归属用户 ID → 查询 → 填写名称/有效期/每日配额/权限范围 → 签发 → **立即复制明文密钥**（只显示一次，服务端只存哈希，无法找回）。每日配额留空或填 0 表示不限额；配额按 `Asia/Shanghai` 自然日计数，用尽后返回 429。
- 权限范围：`leaderboard:read`（排行榜）、`dictionary:read`（系统词库目录）；按最小必要授予。
- 吊销：确认后立即生效（网关每次请求实时校验，无缓存）；已吊销密钥不可恢复，需要重新签发。
- 对外调用：`curl -H "X-API-Key: kd_xxx" http://<网关>/api/v1/open/leaderboard?period=week&limit=20`。
- 调用量：列表展示今日/近 7 天次数，点「明细」查看按日统计；计数由 auth-svc 校验通过后写 Redis（`openapi:usage:<keyId>:<yyyy-MM-dd>`，保留 8 天），Redis 故障只降级为 0，不影响开放接口。
- 限流：网关按密钥摘要做固定窗口限流（默认 20 次/秒），可用 `OPEN_API_PER_SECOND` 调整；被限流的请求不调用 auth-svc，也不消耗每日配额。
- 故障语义：401=密钥缺失/无效/过期/吊销；403=scope 不足；429=单密钥频率超限或当日配额用尽；503=auth-svc 不可用（鉴权 fail-closed），先查 auth-svc 健康与网关到 auth-svc 的连通性。限流/配额 Redis 故障时会放行并告警。

### 6.6 历史统计重算

旧版本曾把 `user_info.avg_*` 写成「最近一局」值，升级后可执行一次性重算（脚本口径见 [指标字典](../overview/metrics-dictionary.md) §3.4）：

```bash
# 1. 先备份 typing_game_user.user_info（或整库快照）
# 2. 低峰期执行，幂等，可重复跑
mysql -h <host> -uroot -p < typingGame/deploy/migrations/005-recompute-user-summary.sql
```

脚本末尾的一致性查询应返回 0 行。重算覆盖旧快照，无反向脚本；需要回退时恢复备份。日统计 `user_daily_stats` 不在该脚本范围内，若需重建另按对局时间窗评估。

验证记录（2026-12-10，MySQL 8.0.30 临时实例）：seed 3 条对局（其中两局总分并列 300）与 1 个无对局账号后连续执行两次，得到 `game_num=3`、加权均值 `avg_speed=200.00`/`avg_accuracy=80.00`、`peak_accuracy=99.00`、`best_score=300`、并列取最早 `record_id` 的 `best_round=2`/`best_speed=220.00`/`best_accuracy=99.00`；无对局账号原快照保持不变；两次执行后一致性查询均返回 0 行。生产执行仍需按上节先备份并留档基线。

### 6.7 数据保留期清理

四个服务各自带一个每日清理任务，**默认关闭且默认 dry-run**，未经 staging 验证不得在生产打开：

| 服务 | 清理对象 | 默认期限 | 执行时刻（Asia/Shanghai） |
|------|----------|----------|---------------------------|
| game-core-svc | `game_session`/`game_round`/`monster_attempt`/`monster_parent_relation`、`game_record`、`user_model_adapt_logs` | 730 天 | 03:30 |
| chat-svc | 聊天消息、附件文件与元数据、系统通知 | 消息/附件 365 天，通知 90 天 | 03:40 |
| ai-svc | AI 会话与其消息（按会话最后活动时间） | 180 天 | 03:50 |
| admin-svc | `admin_operation_log` | 365 天 | 04:00 |

- 开关：`retention.cleanup.enabled=true` 才注册任务；`retention.cleanup.dry-run` 默认 `true`。在 compose 中对应 `RETENTION_CLEANUP_ENABLED` / `RETENTION_CLEANUP_DRY_RUN`（见 `deploy/env/*.env.example`）。
- 上线步骤：先把 staging 的 `RETENTION_CLEANUP_ENABLED=true` 保持 dry-run，观察日志 `保留期清理试运行(未删除): ...` 的影响行数是否与预期一致；确认后再置 `RETENTION_CLEANUP_DRY_RUN=false`，并在生产重复同一流程。
- 期限调整：用属性 `retention.cleanup.game-session-days` / `game-record-days` / `model-log-days` / `chat-message-days` / `chat-attachment-days` / `notification-days` / `ai-conversation-days` / `admin-log-days` 覆盖；`retention.cleanup.cron` 可改执行时间（单服务内统一）。
- 判定口径：对局按会话开始时间、消息按发送时间、AI 按会话最后活动时间、通知/审计日志按创建时间；只删明细，`user_daily_stats`、`character_stats` 等汇总不删除。备份中的历史数据不受影响。
- 级联影响：`game_record` 删除会按数据库外键级联删除该局的 `monster_data`、`user_model_adapt_logs` 与 `leaderboard_entry`；排行榜为「历史最佳单局」口径，超过保留期的旧最佳成绩会随之消失。若业务要求榜单长期保留，需先设计榜单快照再开启清理。
- 回滚：把 `RETENTION_CLEANUP_ENABLED` 置回 `false` 并重启对应服务即可停止；已删除数据只能从备份恢复，恢复后需重新评估保留策略，避免把应删除的数据再次带回生产。

### 6.8 网关限流

- 网关对来源 IP 与登录用户（按令牌 SHA-256 摘要）各做一条固定窗口限流，超限返回 429；默认每 IP 30 次/秒、每用户 20 次/秒。
- 后端选择：`typing.gateway.rate-limit.backend=memory|redis`（compose 变量 `GATEWAY_RATE_LIMIT_BACKEND`）。`memory` 只对单实例生效；**多实例部署必须用 `redis`**，否则各实例独立计数、总限额成倍放大。staging/prod 模板已默认 `redis`。
- Redis 实现用 Lua `INCR+PEXPIRE` 按 epoch 窗口原子计数，键形如 `gw:ratelimit:<ip|user>:<标识>:<窗口序号>`；用户标识为令牌摘要，原始令牌与摘要都不写日志。
- 降级：Redis 异常或超过 `GATEWAY_RATE_LIMIT_TIMEOUT_MS`（默认 300ms）时限流放行，并输出「网关限流 Redis 不可用，已放行」告警；网关 `/actuator/health` 不包含 Redis 状态，避免限流旁路影响探活。
- 调整限额：`GATEWAY_IP_PER_SECOND` / `GATEWAY_USER_PER_SECOND`（或 `typing.gateway.ip-per-second` / `user-per-second`）；压测临时抬高方式见 `typingGame/deploy/loadtest/README.md` §3，结束后必须恢复。
- 内存实现的桶数量上限由 `GATEWAY_RATE_LIMIT_MAX_BUCKETS`（默认 20000）控制：达到上限时淘汰旧窗口，同一窗口的新来源直接 429，防止大量伪造来源撑爆进程内存。
- 开放读接口另有一条按 API Key 摘要的限流（`typing.gateway.open-api.per-second` / `OPEN_API_PER_SECOND`，默认 20 次/秒），与每日配额配合使用；限流键只存 SHA-256 摘要，不保存明文密钥。

## 7. 故障处置

| 现象 | 优先排查 | 处置 |
|------|----------|------|
| 网关 502/503 | `docker compose ps`、目标服务健康、Nacos 注册 | 拉起服务；确认服务名/端口/context-path 与网关路由一致 |
| 大面积 401 | `JWT_SECRET` 是否被改、Redis 是否可写、系统时间 | 统一密钥后重新登录；Redis 恢复后重新签发 |
| 登录失败（用户不存在） | `auth_credential` 是否完成凭证迁移 | 执行 `deploy/migrations/001-auth-credential-up.sql` |
| 结算报错 | MySQL 连接、game-core 日志、Flyway 是否为 validate 失败 | 恢复数据库连接；禁止改 `ddl-auto` |
| 统计不更新 | 异步汇总日志、`user_daily_stats` 是否有当日数据 | 重放对局汇总（人工核对后执行） |
| AI 无回复/降级 | 供应商密钥、配额、网络、`ai-svc` 日志 | 切换备用供应商；全失败按降级文案处理 |
| 开放接口 503 | auth-svc 健康、网关到 auth-svc 连通、`OPEN_API_AUTH_BASE_URL` | 拉起 auth-svc；超时过短时调大 `OPEN_API_VALIDATE_TIMEOUT_MS`；期间第三方集成暂停而非放行 |
| IM 连不上 | `/ws/im?token=` 票据是否过期、chat-svc 健康 | 刷新令牌重连；检查网关 `/ws/**` 路由 |
| 后台 403 | 账号角色、分区映射、是否误用数据域写接口 | 用超级管理员核对角色；数据域写操作需提权 |
| 磁盘将满 | MySQL 数据、容器日志、备份文件 | 清理旧备份与日志；扩容后再继续写入 |

> 任何涉及删库、批量改数据、重置密码的操作，先备份并记录操作人、时间、SQL 与影响范围。

## 8. 安全要求

- 生产必须替换默认口令与 `JWT_SECRET`，开启 Nacos 鉴权，限制 3306/6379/8848 对外暴露。
- 管理端只对可信网络开放；`/internal/**` 不得经网关暴露。
- 登录失败锁定：默认 5 次账密错误后冷却 15 分钟（Redis 键 `auth:login:fail:<username>`，可用 `AUTH_LOGIN_MAX_FAILURES` / `AUTH_LOGIN_LOCK_MINUTES` 调整）；需紧急解锁时删除对应键。
- 该锁定按用户名计数，恶意锁定他人账号的风险由网关 IP 限流与人工解锁共同承担。
- 双因素认证：默认全员可选，可用 `AUTH_MFA_REQUIRED_ROLES`（逗号分隔，如 `admin,platform_admin`）强制指定角色；生产必须注入 `AUTH_MFA_ENCRYPTION_KEY`（Base64 的 16/24/32 字节），未注入时由 `JWT_SECRET` 派生且只适合本地。用户丢失验证器时使用一次性恢复码登录后重新绑定；恢复码全部丢失需按流程核验身份后由 DBA 清除该账号 `mfa_*` 字段并通知用户重绑。更换加密密钥会让已绑定用户无法解密，需先确保恢复码可用。
- 日志禁止输出密码、token、密钥；导出、后台查询等敏感操作按角色审计。
- 开放读 API Key 属于长期凭证：仅超级管理员可签发/吊销；密钥以哈希存储、创建后只显示一次；网关转发前剥离 `X-API-Key`，下游服务日志中不会出现明文。
- 依赖与镜像定期扫描；发布前确认无高危漏洞。

## 9. 例行任务

| 周期 | 任务 |
|------|------|
| 每日 | 健康与告警巡检、备份结果确认、异常登录与 5xx 查看 |
| 每周 | 慢查询与表增长、角色变更复核、内容审核、磁盘余量 |
| 每月 | 依赖与镜像升级评估、密钥与证书检查、容量评估 |
| 每季度 | 按 [备份/容灾/回滚手册](backup-and-recovery.md) 做一次恢复演练并记录 |
