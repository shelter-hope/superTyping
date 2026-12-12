# 容量压测脚本（k6）

> 状态：现状。仅包含脚本与待校准基线，**仓库中没有、也不允许编造压测结果**。
> 真实数据必须在 staging（写链路）或生产低峰期（只读链路）执行后，记录到发布/验收记录中。

## 1. 脚本与覆盖链路

| 脚本 | 链路 | 写入 | 建议环境 |
|------|------|------|----------|
| `read-path.js` | 登录 → 排行榜 → 系统词库 → 游戏配置 → 用户配置 | 仅登录会话 | staging / prod 低峰 |
| `settle-path.js` | 登录 → `POST /api/v1/game/records`（结算写入） | 对局、字符统计、排行榜、自适应难度 | **仅 staging / 专用压测库** |

未覆盖：文件上传、IM WebSocket、AI 对话（受外部供应商配额与费用限制，按需单独压测）。

## 2. 待校准基线

阈值写在脚本 `options.thresholds` 中，是**目标值而非已达成结论**：

| 指标 | 只读链路 | 结算链路 |
|------|----------|----------|
| P95 延迟 | < 500ms（排行榜/词库 < 400ms） | < 1000ms（提交 < 800ms） |
| 错误率 | < 1% | < 2% |
| 目标并发 | 50 VU（可按容量逐步上调） | 10 VU |

校准方法：从低并发开始（如 10 VU），每轮提升一档，记录 RPS、P95、错误率与服务器 CPU/内存/数据库连接数，直到 P95 或错误率触线；把稳定档位写入验收记录，并把脚本阈值调整为实测值。

## 3. 执行前置：抬高网关限流

网关默认每 IP 每秒 30 次、每令牌每秒 20 次（`typingGame/api-gateway/src/main/resources/application.yml` 的 `typing.gateway.ip-per-second` / `user-per-second`）。单机压测会先撞限流，结果无意义。

压测环境临时通过环境变量覆盖（Spring 属性优先级高于 yml），结束后必须恢复：

```bash
# 在 typingGame 目录，压测用的 env 文件追加一行（不要提交）
SPRING_APPLICATION_JSON={"typing":{"gateway":{"ip-per-second":10000,"user-per-second":10000}}}

docker compose --env-file .env.staging up -d --no-deps --force-recreate api-gateway
```

压测完成后删除该行并重建网关，或用 `docker compose ... up -d --no-deps api-gateway` 恢复默认。

## 4. 账号与数据隔离

- 只读链路可复用普通账号；写链路必须新建专用账号（如 `loadtest`），禁止使用 `admin` 或真实用户。
- 写链路结束后清理压测数据（staging 优先直接恢复压测前快照）：

```sql
-- 例：按压测账号与时间窗清理对局（其余派生统计建议用快照恢复，避免遗漏）
DELETE FROM typing_game_game.game_record
WHERE user_id = <压测账号 userId> AND create_time >= '<压测开始时间>';
```

排行榜、字符统计、用户日统计会随对局写入产生派生数据；生产环境**不得**用 SQL 手工清理，只使用 staging 或快照恢复。

## 5. 运行方式

本机 k6：

```bash
k6 run -e BASE_URL=http://127.0.0.1:8080 -e TEST_USERNAME=test -e TEST_PASSWORD=test123 read-path.js

k6 run -e ENABLE_WRITE=true -e BASE_URL=http://staging.example.com \
  -e TEST_USERNAME=loadtest -e TEST_PASSWORD='<口令>' settle-path.js
```

Docker（无需本机安装 k6）：

```bash
docker run --rm -i -v ${PWD}:/scripts \
  -e BASE_URL=http://host.docker.internal:8080 \
  -e TEST_USERNAME=test -e TEST_PASSWORD=test123 \
  grafana/k6 run /scripts/read-path.js
```

常用参数：`-e VUS=100` 调整并发；`--summary-export=result.json` 导出结果归档。

### 5.1 本机备用工具（未安装 k6 时）

`local/LocalReadLoadTest.java` 是 JDK 22 单文件工具，接口组合与 `read-path.js` 一致（登录 → 排行榜 → 系统词库 → 游戏配置 → 用户配置），用虚拟线程施压并输出每接口计数、错误、429 与 P50/P95/P99：

```bash
# 在 typingGame 目录：java <文件> <并发> <秒数> <迭代间隔ms>
java deploy/loadtest/local/LocalReadLoadTest.java 10 30 100
# 可用环境变量覆盖：BASE_URL / TEST_USERNAME / TEST_PASSWORD / THINK_MS
```

边界：结果只代表当前本机与当前数据量，**不能**替代 staging/prod 正式容量基线；运行前同样需要抬高网关限流（`GATEWAY_IP_PER_SECOND` / `GATEWAY_USER_PER_SECOND`），否则会先撞 429。

`local/LocalSettleLoadTest.java` 是结算写链路工具，请求体与 `settle-path.js` 对齐（`POST /api/v1/game/records`），默认**只做参数与连通性自检、不写入**，必须显式加 `--write` 才会真正提交对局：

```bash
# 在 typingGame 目录：java <文件> --write <并发> <秒数> <迭代间隔ms>
java deploy/loadtest/local/LocalSettleLoadTest.java --write 10 30 300
# 账号默认 loadtest_writer，可用 TEST_USERNAME / TEST_PASSWORD / BASE_URL 覆盖
```

**会真实写入对局记录、字符统计、排行榜与自适应参数**：只能在本人本机测试库或专用压测库执行，禁止指向 staging 以外的共享/生产库；执行后按压测账号与时间窗清理，或直接恢复快照。同只读工具一样，结果不替代 staging 正式基线。

## 6. 结果记录模板

```
日期 / 环境：
版本（IMAGE_TAG）：
脚本与参数（VUS、时长）：
结果：RPS ___ / P95 ___ ms / 错误率 ___% / 阈值是否通过
服务器观察：CPU ___、内存 ___、MySQL 连接 ___、网关 429 次数 ___
结论：容量档位 ___；瓶颈 ___；后续动作 ___
```
