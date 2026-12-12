# 多环境部署与发布手册

> 状态：现状。适用版本：`master`（2026-12）。面向发布负责人、值班与运维。
> 关联：[运营手册](operations-manual.md)、[备份/容灾/回滚手册](backup-and-recovery.md)、[可观测性说明](../../typingGame/docs/observability.md)、[安全基线](../architecture/security-baseline.md)。

## 1. 环境矩阵

| 环境 | 用途 | 编排文件 | 镜像来源 | 数据库 |
|------|------|----------|----------|--------|
| 本地 | 开发自测 | `typingGame/docker-compose.yml` | 本地 `docker compose build`（`IMAGE_TAG=local`） | Compose 内置 MySQL/Redis/Nacos |
| staging | 发布前验证 | 同一编排 + `--env-file .env.staging` | GHCR 版本镜像，`IMAGE_PULL_POLICY=always` | 独立实例，可用演示级资源，口令不得用默认值 |
| prod | 生产 | 同一编排 + `--env-file .env.prod` | GHCR 不可变版本镜像，禁止 `latest` | 独立实例，Nacos 必须开启鉴权 |

三套环境共用一份 `docker-compose.yml`，差异全部通过环境变量表达：`IMAGE_PREFIX`、`IMAGE_TAG`、`IMAGE_PULL_POLICY`、口令、CORS、AI 与 Nacos 鉴权参数。模板见：

- [`typingGame/deploy/env/staging.env.example`](../../typingGame/deploy/env/staging.env.example)
- [`typingGame/deploy/env/prod.env.example`](../../typingGame/deploy/env/prod.env.example)

不要把填好的 `.env.staging` / `.env.prod` 提交到仓库，也不要打进镜像。

## 2. 镜像构建与推送

流水线：[`.github/workflows/release.yml`](../../.github/workflows/release.yml)。触发方式：

1. **手动发布**：Actions → Release → Run workflow，填写版本号（如 `1.4.0`），可选是否同时推送 `latest`。
2. **标签发布**：推送 `v*` 标签（如 `v1.4.0`），版本号取标签名，并自动推送 `latest`。

流水线步骤：

1. `build-backend`：`mvn -B -DskipTests -DskipITs package` 构建全部可部署模块，上传 jar 构件；
2. `build-frontend`：`pnpm install --frozen-lockfile`、`pnpm run build`，归档 `app-64/dist`；
3. `images`：矩阵并行构建 10 个镜像（`api-gateway` + 9 个服务），推送到 GHCR。

镜像命名：

```
ghcr.io/<owner>/<service>:<版本号>
ghcr.io/<owner>/<service>:latest     # 仅手动勾选或标签触发时推送
```

注意：

- 仓库需允许 Actions 写入 Packages（工作流已声明 `packages: write`）；首次推送后在 Packages 中确认可见性。
- 测试门禁由 CI（`.github/workflows/ci.yml`）负责，release 中跳过测试；**不得在生产发布前跳过 CI**。
- `latest` 只用于开发/演示；staging 与 prod 的 `IMAGE_TAG` 必须是版本号。

## 2.1 版本号与发布节奏

### 版本号规范（SemVer）

统一使用标准语义化版本 `MAJOR.MINOR.PATCH`：Git 标签写作 `v1.4.0`，镜像与环境变量 `IMAGE_TAG` 写作 `1.4.0`（不带 `v`）。

| 位 | 递增条件 | 示例 |
| --- | --- | --- |
| MAJOR | 对外契约不兼容：删除/改名 REST 字段、破坏性数据库变更、移除配置项或前端路由 | `1.9.0 → 2.0.0` |
| MINOR | 向后兼容的新能力：新接口、新页面、新应用、新运营配置项 | `1.4.0 → 1.5.0` |
| PATCH | 向后兼容的修复、文案、样式、依赖与构建调整 | `1.4.0 → 1.4.1` |

- 预发布用后缀 `1.5.0-rc.1`，只允许部署到 staging。
- 版本号以发布入参或 `v*` 标签为唯一来源；`app-64/package.json` 的 `version` 不作为镜像与制品命名依据，需要时可在同一提交同步为该版本。
- 同一版本号的镜像**不可覆盖重推**；修复必须发新的 PATCH 版本，保证回滚目标可追溯。

### 发布节奏

- 采用**按需发布**，不设固定周期，不为凑节奏而发布。
- 触发条件：用户可见缺陷（PATCH）、安全修复（立即发 PATCH）、阶段性能力完成且 staging 验收通过（MINOR）。
- 每次发布必须写 GitHub Release Notes 作为变更日志，并归档发布记录（§8）；里程碑用 MINOR 版本表达，不另建编号体系。
- 硬性约束：不得跳过 CI 发布；prod 不得使用 `latest`；迁移未验证不得发布。

### 变更日志

- 以 GitHub Release（标签 `vX.Y.Z`）为唯一变更日志，按「新增 / 变更 / 修复 / 安全 / 迁移」分组，标注关联任务或提交。
- 仓库不另维护手写 `CHANGELOG.md`，避免与 Release Notes 两份漂移；需要汇总时按 Release 列表导出。

## 3. 发布前置检查

发布前在本地或 CI 完成：

```bash
cd typingGame && mvn -o test                         # 后端全量测试（含 ArchitectureTest）
cd app-64 && pnpm test && pnpm run build             # 前端单测与生产构建
cd typingGame && pwsh ./deploy/verify-migrations.ps1 # 改了数据库或部署配置时
```

其中迁移校验要求空库执行全部 Flyway 脚本后表数量与脚本一致、无跨 schema 外键。**数据库变更只允许前向迁移**，删除列/表等破坏性变更需要单独评审并在低峰期执行。

### 3.1 发布清单

每个版本按下列顺序勾选，缺项不得进入 prod：

- [ ] CI 通过（后端 `mvn -B test` + 覆盖率门禁，前端 `pnpm test` / `pnpm run build`）
- [ ] 版本号已确定（SemVer），GitHub Release Notes 已按「新增/变更/修复/安全/迁移」写好
- [ ] 迁移已跑 `verify-migrations.ps1`；破坏性变更已评审并准备回滚脚本或备份恢复方案
- [ ] staging 部署完成，`smoke.ps1` 通过，[验收用例集](acceptance-cases.md) 抽测通过，抽测用例 ID 与结果已写入发布记录（§8）
- [ ] prod 数据库已备份并校验可读，备份文件与 SHA256 已留档
- [ ] `.env.prod` 口令、`JWT_SECRET`、CORS、AI 密钥与 Nacos 鉴权已逐项核对
- [ ] 上一验证版本号与单服务回滚命令已写入发布记录
- [ ] 发布后 30 分钟内观测面板无异常（5xx、P95、错误日志、429）

## 4. 部署 staging

```bash
cd typingGame
cp deploy/env/staging.env.example .env.staging        # 填值：口令、JWT_SECRET、CORS、AI 密钥
docker compose --env-file .env.staging pull
docker compose --env-file .env.staging up -d
docker compose --env-file .env.staging ps
pwsh ./deploy/smoke.ps1                               # 默认检查网关 + 7 个核心服务（共 8 个健康检查）
```

需要实验能力或独立子产品时（按需，不默认启用）：

```bash
docker compose --env-file .env.staging --profile lab up -d lab-svc
docker compose --env-file .env.staging --profile civ up -d civ-svc
pwsh ./deploy/smoke.ps1 -IncludeLab
```

验收按 [验收用例集](acceptance-cases.md) 抽测：登录、首局训练、结算与统计、导出、AI 配额、后台三分域权限与只读角色、开放 API Key 与开发者文档页。抽测用例 ID、结果与证据链接写入 §8 发布记录的「验收抽测」字段；失败项未清零不得进入 prod。

## 5. 部署 prod

1. 确认 staging 验收通过，且 `IMAGE_TAG` 指向已验证的版本。
2. 备份数据库（见 [备份/容灾/回滚手册](backup-and-recovery.md) §2），确认备份文件可读。
3. 准备 `.env.prod`：全部口令使用随机强口令，`JWT_SECRET` 用 `openssl rand -base64 48` 生成，`NACOS_AUTH_ENABLE=true` 并填入 token/identity/账号。
4. 更新镜像与滚动重启：

```bash
cd typingGame
docker compose --env-file .env.prod pull
docker compose --env-file .env.prod up -d --no-deps user-svc auth-svc game-core-svc ai-svc chat-svc dict-svc admin-svc
docker compose --env-file .env.prod up -d --no-deps api-gateway   # 网关最后更新，先下游后入口
```

5. 每次更新后检查：

```bash
docker compose --env-file .env.prod ps
docker compose --env-file .env.prod logs --tail=100 <service>
curl -fsS http://127.0.0.1:8080/actuator/health
pwsh ./deploy/smoke.ps1
```

6. 打开观测栈并确认面板无异常（5xx、P95、错误日志）：

```bash
docker compose --env-file .env.prod --profile observability up -d
```

- Prometheus `http://<host>:9090`、Grafana `http://<host>:3000`（账号由 `GRAFANA_ADMIN_*` 指定）。
- `smoke.ps1` 直连各服务端口做健康检查，因此宿主机需能访问 8080–8089。生产必须用防火墙/安全组把这些端口限制为内网，仅对公网开放 8080；Prometheus/Grafana 只在内网或堡垒机后访问。

## 6. 回滚

### 6.1 应用回滚

镜像不可变，回滚等于把版本号指回上一个已验证版本：

```bash
cd typingGame
# .env.prod 中把 IMAGE_TAG 改为上一个版本（如 1.3.2）
docker compose --env-file .env.prod pull
docker compose --env-file .env.prod up -d --no-deps <service>
```

建议顺序：先回滚出问题的服务，观察健康与错误率；必要时再回滚网关。单服务回滚不需要重启其他服务。

### 6.2 数据库回滚

表结构只允许前向修复。确需回退时：

- 仅当迁移有配套 `deploy/migrations/*-down.sql` 时才按逆序执行；
- 破坏性变更（删列、删表、改类型）必须先恢复备份，执行窗口内停止写入；
- 恢复后必须重新跑 `verify-migrations.ps1` 与 `smoke.ps1`。

### 6.3 配置回滚

- 规则灰度/回滚：管理台「游戏规则」按版本回滚或关闭灰度开关（见运营手册 §6）。
- 用户可见开关（实验能力、文明树）通过前端构建变量与 Compose profile 控制，回滚即恢复默认：不启动 `lab-svc`/`civ-svc`，前端重新构建时保持 `VITE_ENABLE_EXPERIMENTS` 未开启。

## 7. 已知限制

| 限制 | 影响 | 当前处理 |
|------|------|----------|
| 网关限流默认内存实现 | 未显式切换 redis 时，多实例部署下限流按实例生效、总量放大 | staging/prod env 模板已设 `GATEWAY_RATE_LIMIT_BACKEND=redis`；扩容前确认该变量生效（见运营手册 §6.8） |
| 规则缓存依赖 Redis 广播 | Redis 故障时其他实例可能短暂使用旧规则 | 发布后广播 `game:rule-config:invalidate`（事务提交后发送），本实例始终立即生效；Redis 恢复后可在管理端「刷新规则缓存」或重启收敛 |
| 文件存储为本地盘 | 容器重建后上传文件丢失，多实例不共享 | 挂载卷或迁移对象存储；当前单机部署需为 `/app/uploads` 挂持久卷 |
| 无自动扩缩容与编排平台 | 容量调整靠手工 | 按容量压测结果调整 `JAVA_OPTS` 与实例数；K8s 迁移另行规划 |
| 无独立部署流水线到目标主机 | 部署仍为人工执行 | release 只产镜像；部署命令按本文执行，操作留痕到发布记录 |

## 8. 发布记录模板

每次发布在团队记录中保留以下信息：

```
版本：1.4.0
镜像：ghcr.io/<owner>/*:1.4.0
变更日志：GitHub Release v1.4.0（新增/变更/修复/安全/迁移）
变更：<关联任务/提交>
迁移：无 / Vx（已跑 verify-migrations）
备份：<备份文件与校验结果>
发布人 / 复核人：
开始 / 结束时间：
冒烟结果：通过 / 失败项
验收抽测：<用例 ID 与结果，如 A2/B2/C1/D1/E2/F1/G2/H3 通过>（证据：<链接或附件>）
回滚预案：上一版本 1.3.2
```
