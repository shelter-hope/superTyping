# 可观测性基线

> 状态：现状（2026-12-11，已接入 Loki/Promtail/Grafana 与可选 Zipkin 分布式追踪）
> 目标：本地/演示栈能回答四个问题——服务是否活着、错误是否变多、延迟是否变高、某次请求的日志在哪。

---

## 1. 指标

### 1.1 暴露方式

所有服务均暴露 Actuator 端点（服务端口不对外网开放，网关不转发 `/actuator/**`）：

| 端点 | 用途 |
|------|------|
| `/actuator/health` | 存活/就绪探针（容器 healthcheck 使用） |
| `/actuator/metrics` | 指标浏览（排查用） |
| `/actuator/prometheus` | Prometheus 抓取格式 |
| `/actuator/loggers` | 动态查看/临时调整日志级别（`POST` 设置 `configuredLevel`） |

服务路径 = `/{context-path}/actuator/...`，例如 `http://127.0.0.1:8081/user-svc/actuator/prometheus`；网关为 `http://127.0.0.1:8080/actuator/prometheus`。

公共标签 `application=${spring.application.name}`，用于多服务聚合。

> `/actuator/loggers` 只用于排障临时调级；调整后应恢复，禁止把 DEBUG 长期留在生产。

### 1.2 抓取与告警

```powershell
# 仅启动观测栈（服务需先起来）
docker compose --profile observability up -d
```

- 抓取配置：`typingGame/deploy/observability/prometheus.yml`
- 告警规则：`typingGame/deploy/observability/alerts.yml`
- Prometheus UI：`http://localhost:9090`
- Grafana UI：`http://localhost:3000`（默认 `admin/admin`，可用 `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` 覆盖）

Grafana 自动装配 Prometheus/Loki 数据源与「键域（KeyDom）运维总览」看板（`deploy/observability/grafana/dashboards/keydom-overview.json`），包含：

| 面板 | 数据源 | 说明 |
|------|--------|------|
| 服务存活（up） | Prometheus | 任一下游不可抓取立即变红 |
| HTTP 5xx 速率 | Prometheus | 按 `application` 拆分 |
| HTTP P95 延迟 | Prometheus | 与 `HighLatencyP95` 告警同口径 |
| JVM 堆使用率 | Prometheus | 与 `JvmHeapHigh` 告警同口径 |
| 网关限流（429）速率 | Prometheus | 异常流量或阈值过低 |
| 错误日志条数 / 最近错误日志 | Loki | 直接检索集中日志 |

最小告警集：

| 告警 | 条件 | 级别 |
|------|------|------|
| `ServiceDown` | `up == 0` 持续 1 分钟 | critical |
| `HighHttp5xxRate` | 5xx 占比 > 5%，持续 5 分钟 | critical |
| `HighLatencyP95` | P95 > 1s，持续 5 分钟 | warning |
| `GatewayRateLimitSpike` | 网关 429 > 1 次/秒，持续 5 分钟 | warning |
| `JvmHeapHigh` | 堆使用率 > 90%，持续 10 分钟 | warning |

> `civ-svc` 是独立子产品，默认不抓取；以 `--profile civ` 启动后如需监控，自行在 `prometheus.yml` 增加 job，并在 promtail 查询时用 `service="civ-svc"` 过滤。

---

## 2. 日志

### 2.1 链路与格式

- 统一 SLF4J：业务日志由各服务 `log.info/warn/error` 输出到容器 stdout。
- 网关为每个请求生成/透传 `X-Trace-Id`，服务侧 `TraceIdFilter` 写入 MDC 并清理；日志级别列输出 `[trace:<id>]`，可跨服务检索同一请求。
- 审计日志：后台写操作落库 `admin_operation_log`，敏感字段已脱敏（见 [安全基线](../architecture/security-baseline.md)）。
- 关键业务标识：`userId`、`recordId`、`dictId` 等按项目规范输出；禁止输出密码、令牌、密钥。

### 2.2 集中采集

启用 `observability` profile 后：

| 组件 | 作用 | 端口 |
|------|------|------|
| Promtail | 通过 Docker socket 自动发现本栈容器，按 compose 服务名打 `service` 标签并推送 | 9080（容器内） |
| Loki | 单机文件存储，默认保留 7 天（`loki-config.yml`） | 3100 |
| Grafana | 用 Explore 或总览看板检索日志 | 3000 |

- 只采集带 compose 服务标签的容器；直接用 IDE 启动的服务不在采集范围，需看控制台日志。
- 应用日志由 Docker `json-file` 驱动轮转（单文件 10MB、保留 5 个），见 `docker-compose.yml` 的 `x-service-defaults`。

常用 LogQL：

```logql
# 按 traceId 串联一次请求
{service=~".+-svc|api-gateway"} |= "<X-Trace-Id 响应头>"

# 某服务最近错误
{service="game-core-svc"} |~ "(?i)error|exception"

# 网关错误
{service="api-gateway"} |~ "(?i)error"
```

### 2.3 尚未覆盖

1. Zipkin 为可选组件且默认关闭，本地未做常驻追踪；生产若需要长期留存 span，应换持久化存储或托管追踪服务。
2. 生产环境建议 Loki 使用对象存储与多副本，Promtail 换成 Alloy/DaemonSet 采集。

---

## 3. 分布式追踪

- 依赖：所有运行时服务引入 `micrometer-tracing-bridge-brave` + `zipkin-reporter-brave`；网关入口创建 trace，基于 `RestTemplateBuilder` 构建的跨服务客户端自动透传 B3 头，同一条请求在 Zipkin 中呈现为完整 span 树。
- 开关：默认关闭（`management.tracing.enabled=${TRACING_ENABLED:false}`）；打开后按 `TRACING_SAMPLE_RATE`（默认 `0.1`）采样，span 上报到 `ZIPKIN_ENDPOINT`（默认 `http://zipkin:9411/api/v2/spans`）。
- 启用方式（观测栈同时启动 Zipkin）：

```powershell
# PowerShell 5.1
$env:TRACING_ENABLED='true'
docker compose --profile observability up -d
```

- Zipkin UI：`http://localhost:9411`，可按服务名、span 名与耗时筛选。
- 与 `X-Trace-Id` 的关系：`X-Trace-Id` 仍是请求级日志串联标识（网关生成/透传、服务写入 MDC）；分布式追踪使用 Brave 生成的 traceId/spanId（B3 传播）。两者互不影响：先用响应头 `X-Trace-Id` 找到日志，再在 Zipkin 按服务与时间查看 span 耗时。
- 生产建议：内存存储只适合本地/演示；生产使用持久化后端或托管服务，并在入口层限制 `9411` 仅监控网段可达；样本率按流量与成本调整。

---

## 4. 本地排查顺序

1. `./deploy/smoke.ps1`：确认默认栈 8 个服务（网关 + 7 个核心服务）健康与核心链路；启用 `--profile lab` 后加 `-IncludeLab` 一并检查实验服务。
2. `http://localhost:8080/actuator/health`：网关与下游聚合健康。
3. `docker compose logs -f <service>`：看启动失败、异常堆栈。
4. `http://localhost:3000`：Grafana 总览看 `up`、5xx、P95、堆使用与错误日志；`http://localhost:9090` 看原始指标与告警。
5. 拿到响应头 `X-Trace-Id` 后，在 Grafana Explore（Loki）按 traceId 检索跨服务日志；开启追踪后在 `http://localhost:9411` 查看同一时段的 span 耗时。
6. 需要更细日志时，用 `POST /{context-path}/actuator/loggers/<logger>` 临时调到 DEBUG，排查完恢复。
7. 后台 `GET /api/v1/admin/operation-logs`：最近敏感操作与失败请求。

---

## 5. 关联文件

- `typingGame/deploy/observability/prometheus.yml`
- `typingGame/deploy/observability/alerts.yml`
- `typingGame/deploy/observability/loki-config.yml`
- `typingGame/deploy/observability/promtail-config.yml`
- `typingGame/deploy/observability/grafana/provisioning/`（数据源与看板装配）
- `typingGame/deploy/observability/grafana/dashboards/keydom-overview.json`
- `typingGame/*/src/main/resources/application.yml`（`management` 段）
- `typingGame/deploy/smoke.ps1`
- `docs/architecture/security-baseline.md`
