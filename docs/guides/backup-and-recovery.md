# 键域（KeyDom）备份 / 容灾 / 回滚手册

> 状态：现状。适用版本：`master`（2026-12）。面向运维与值班人员。
> 目标：明确备份范围、恢复步骤、应用回滚与演练清单。文中 RPO/RTO 为建议目标值，需通过演练确认。

## 1. 备份范围与优先级

| 组件 | 是否必须备份 | 内容 | 丢失影响 |
|------|--------------|------|----------|
| MySQL | **必须** | 9 个 schema：`typing_game_user`、`_auth`、`_game`、`_chat`、`_dict`、`_ai`、`_lab`、`_civ`、`_admin` | 账号、对局、统计、词库、会话等业务数据全部丢失，不可重建 |
| Redis | 可选 | `dump.rdb`（JWT 吊销标记、IM WS 票据、在线状态、限流计数、好友事件，均带 TTL/可重建） | 已登出的旧令牌可能恢复可用；WS 需重连；在线状态与限流计数重置；可轮换 `JWT_SECRET` 强制全员重新登录 |
| Nacos | 可选 | `/home/nacos/data` | 仅服务注册信息；服务重启后自动重新注册 |
| 应用镜像 | 建议 | 发布镜像标签与构建版本 | 回滚需重新构建，延长恢复时间 |
| 配置/密钥 | **必须** | `.env`、`JWT_SECRET`、AI Key、Nacos 账号 | 无法还原运行环境 |

> 事实源只有 MySQL；Redis 与 Nacos 不承载不可重建的业务数据。

## 2. 备份策略

| 项 | 建议 |
|----|------|
| 频率 | 每日一次全量逻辑备份；重大变更前手动追加一次 |
| 保留 | 7 日 + 4 周 + 6 月（按合规要求调整） |
| 位置 | 至少一份离线/异机；不要与数据库同盘 |
| 校验 | 备份后检查文件非空、含 `CREATE DATABASE`、记录大小与 SHA256 |
| 加密 | 含个人信息，传输与落盘加密，访问按最小权限 |
| 目标 | RPO ≤ 24h，RTO ≤ 2h（单机恢复，需演练验证） |

### 2.1 MySQL 全量备份

```bash
# 在 typingGame 目录执行；MYSQL_PWD 由容器内环境变量提供，避免命令行明文
docker exec mysql sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysqldump -uroot \
  --default-character-set=utf8mb4 --single-transaction --routines --triggers \
  --set-gtid-purged=OFF --databases \
  typing_game_user typing_game_auth typing_game_game typing_game_chat typing_game_dict \
  typing_game_ai typing_game_lab typing_game_civ typing_game_admin' \
  > backup-$(date +%Y%m%d-%H%M%S).sql
```

Windows PowerShell：

```powershell
docker exec mysql sh -c "MYSQL_PWD=`$MYSQL_ROOT_PASSWORD mysqldump -uroot --default-character-set=utf8mb4 --single-transaction --routines --triggers --set-gtid-purged=OFF --databases typing_game_user typing_game_auth typing_game_game typing_game_chat typing_game_dict typing_game_ai typing_game_lab typing_game_civ typing_game_admin" > "backup-$(Get-Date -Format yyyyMMdd-HHmmss).sql"
Get-FileHash .\backup-*.sql -Algorithm SHA256
```

### 2.2 Redis（可选）

```bash
docker exec redis redis-cli -a "$REDIS_PASSWORD" BGSAVE
docker cp redis:/data/dump.rdb ./redis-dump.rdb
```

### 2.3 Nacos（可选）

```bash
docker compose stop nacos
docker cp nacos:/home/nacos/data ./nacos-data-backup
docker compose start nacos
```

### 2.4 发布镜像留档

`docker-compose.yml` 默认使用 `:local` 标签。生产发布后至少保留上一版本可回退的镜像：

```bash
docker tag typing-game/game-core-svc:local typing-game/game-core-svc:20261210
docker image ls 'typing-game/*'
```

## 3. 恢复

### 3.1 MySQL 全量恢复（停机）

```bash
# 1) 停止写入：先停业务服务，保留 mysql
docker compose stop api-gateway user-svc auth-svc game-core-svc ai-svc chat-svc admin-svc dict-svc

# 2) 恢复（dump 内含 CREATE DATABASE IF NOT EXISTS 与 USE）
docker exec -i mysql sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql -uroot --default-character-set=utf8mb4' < backup-20261210-020000.sql

# 3) 校验各 schema 表数量
docker exec mysql sh -c 'MYSQL_PWD=$MYSQL_ROOT_PASSWORD mysql -uroot -N -e "SELECT table_schema, COUNT(*) FROM information_schema.tables WHERE table_schema LIKE \"typing_game\\_%\" GROUP BY table_schema;"'

# 4) 启动并验证 Flyway validate + 冒烟
docker compose up -d
pwsh ./deploy/smoke.ps1
```

要点：

- 恢复期间禁止服务写入，否则新旧数据混杂；
- `flyway_schema_history` 随 dump 一起恢复，服务启动时 Flyway 只做 validate，不会重跑历史脚本；
- 若只恢复单个 schema，务必确认跨 schema 外键已不存在（本项目不建跨库外键），否则会残留孤立引用。

### 3.2 Redis 恢复（可选）

```bash
docker cp ./redis-dump.rdb redis:/data/dump.rdb
docker compose restart redis
```

若不恢复：轮换 `JWT_SECRET` 并重启所有服务，强制全员重新登录；WS 票据失效由客户端重连解决；在线状态与限流计数会自然重建；也可等待旧令牌自然过期。

### 3.3 Nacos 恢复（可选）

```bash
docker compose stop nacos
docker cp ./nacos-data-backup/. nacos:/home/nacos/data/
docker compose start nacos
```

服务会重新注册；确认 Nacos 控制台服务列表完整后，再跑冒烟。

### 3.4 误删数据的定向恢复

1. 用备份在临时 MySQL 容器（不同端口/卷）恢复，绝不覆盖生产；
2. 在临时库定位目标行，导出为 `INSERT`/`UPDATE` 语句；
3. 审核语句、限定主键与用户范围后，在变更窗口执行；
4. 记录操作人、时间、SQL 与校验结果。

## 4. 应用与数据库回滚

### 4.1 应用回滚

1. 前端：回退到上一发布的前端构建产物（或上一 commit 重新 `pnpm run build` 并发布）。
2. 后端：把上一版本镜像重新打回 `:local` 并只更新目标服务：

```bash
docker tag typing-game/game-core-svc:20261209 typing-game/game-core-svc:local
docker compose up -d --no-deps game-core-svc
pwsh ./deploy/smoke.ps1
```

3. 顺序：先回退出现问题的服务；若接口契约不兼容，先回退调用方（网关/前端），再回退被调方。
4. 回滚后确认健康、5xx、登录、对局结算与导出主流程。

### 4.2 数据库变更回滚

- Flyway 只前向：**禁止修改已执行的迁移文件**（会触发 checksum 校验失败）。
- 每个结构变更必须同时给出回滚方案：
  - 可逆变更：新增 `V{n+1}__rollback_xxx.sql`（删列/删表前先确认无数据依赖）；
  - 破坏性变更（删表、删列、批量改数据）：先备份，变更窗口内执行；回滚只能恢复备份；
- 灰度/规则类变更不走 DDL：用后台版本回滚或关闭灰度即可。
- 空库迁移门禁：任何迁移改动都要跑 `pwsh ./deploy/verify-migrations.ps1`。

## 5. 容灾演练（每季度一次）

| 步骤 | 操作 | 通过标准 |
|------|------|----------|
| 1 | 准备最近一次备份，记录大小与 SHA256 | 文件可读、校验一致 |
| 2 | 启动临时 MySQL 容器并导入备份 | 导入无报错 |
| 3 | 核对 9 个 schema 表数量与关键表行数 | 与备份时记录一致 |
| 4 | 用临时库启动一套服务（改端口/连接串） | 各服务 Flyway validate 通过、健康 UP |
| 5 | 登录、完成一局、查看统计、导出 JSON/CSV | 主链路可用 |
| 6 | 恢复目标：记录实际耗时 | 满足 RTO 目标或有改进项 |
| 7 | 清理临时环境，输出演练记录 | 记录归档，问题有责任人与期限 |

演练记录至少包含：日期、执行人、备份文件、恢复耗时、失败点、改进项。

### 5.1 本地数据层演练记录（2026-12-10）

在 MySQL 8.0.30 临时实例（端口 3307，演练后已关闭并清理数据目录）上，按 §2.1 的 `mysqldump` 参数与 §3.1 的恢复方式演练了数据层备份恢复：

- 准备：执行 `DB/00-create-schemas.sql` 与 9 个服务 V1 迁移，共 48 张表；写入 admin/test 种子账号与 3 条对局记录（含一条 `total_score=500` 的可辨识数据）。
- 备份：`mysqldump --single-transaction --routines --triggers --set-gtid-purged=OFF --databases <9 schemas>`，产物 86,055 字节，含 `CREATE DATABASE`，SHA256 `1537B694…583192CA`，耗时 0.63s。
- 演练：`DROP DATABASE` 删除全部 9 个 schema（模拟误删，确认剩余 0 个）后从 dump 恢复，耗时 0.66s。
- 校验：9 个 schema 表数量一致（48 张），逐表 `CHECKSUM TABLE` 差异 0；恢复后 `game_record` 行数与 `total_score=500` 数据仍在。
- 结论：备份可用、恢复脚本与 dump 参数有效；受当时本机未运行服务限制，本条只覆盖数据层（§5 步骤 1–3、6）；步骤 4–5 已在 2026-12-11 补做（见 §5.2），staging 仍需用目标环境备份复演，生产演练按季度执行并归档记录。

### 5.2 本地服务层演练记录（2026-12-11）

在同一台机器上创建临时 MySQL 8.0.30 实例（3307，独立数据目录），按 §5 步骤 1–5 完整演练：

- 备份：从 3306（演练前本地全栈已验证库）导出 9 个 `typing_game_*` schema，`mysqldump --single-transaction --routines --triggers --set-gtid-purged=OFF --databases`，产物 312,717 字节，含 `CREATE DATABASE`。
- 恢复：`source` 导入 3307 无报错；9 schema 共 63 张表，与源库表数一致；`user_info`、`game_record`、`auth_credential`、`api_key`、`flyway_schema_history` 行数一致。
- 启动服务：gateway + 7 个业务服务以 `SPRING_PROFILES_ACTIVE=local` 启动，仅用 `MYSQL_URL` 覆盖到 3307 对应 schema；启动日志显示 Flyway 在 3307 上 `Successfully validated` 且 `Schema is up to date. No migration necessary.`；8 个 `/actuator/health` 全部 200。
- 主链路：`deploy/smoke.ps1` 退出码 0（登录、用户配置、训练目标、排行榜、系统词库、游戏规则均 200；`/api/v1/internal/users/1` 经网关 404）。
- 写入验证：经网关 `PUT /api/v1/user/training-goals/current` 写入目标 7 局，`training_goal` 新行只出现在 3307；`auth_credential.last_login_at`、`user_info.last_login_time` 也只在 3307 更新，确认读写均落在恢复库。
- 一致性：63 张表逐表 `CHECKSUM TABLE` 对比，除上述 3 张演练写入表外与源库完全一致。
- 清理：停止 8 个服务、关闭 3307、删除临时数据目录与 dump；全程未写入 3306。
- 结论：备份可用于「恢复库启动服务 + 主链路通过」；本记录为本机演练证据，RTO 需在 staging/生产按季度复演确认。

## 6. 应急联系与决策

- 数据损坏：先停止写入 → 保留现场（容器与卷不要删除）→ 备份当前状态 → 再按 §3 恢复。
- 安全事件（密钥泄露）：立即轮换 `JWT_SECRET` 与数据库/Redis 口令，重启全部服务，强制重新登录；排查访问日志。
- 无法在 RTO 内恢复：切换到备用环境/上一版本镜像，优先恢复登录与训练主链路，统计类功能可后补。
- 所有恢复操作必须双人复核并留痕。
