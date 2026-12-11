# 实验室与生产隔离声明（T22）

> 状态：现状。范围：`lab-svc`（群体智能实验室）与前端 `/apps/lab`。
> 目标：生产默认不引用实验能力；实验能力只在显式开启后出现，且不参与主线训练链路。

## 1. 声明

1. **定位**：群体智能实验室（`lab-svc` 8086 + 前端 `/apps/lab`）是实验能力，不是键域主线的训练、统计或社交能力，不承诺生产 SLA。
2. **生产默认隔离**：
   - 默认 Compose 栈不启动 `lab-svc`（`--profile lab` 才启动）；
   - 前端生产构建默认不注册 `/apps/lab` 路由、旧路径 `/lab*` 别名与启动台入口；
   - 网关保留 `/api/v1/lab/**` 路由，但在 `lab-svc` 未部署时只会返回上游不可用（502/503），不构成可用入口。
3. **数据隔离**：`lab-svc` 只写自己的 `typing_game_lab` schema，不读写训练、统计、社交等主线数据；实验快照不进入个人档案、排行榜与 AI 训练摘要。
4. **依赖方向**：主线服务不得依赖 `lab-svc`；`lab-svc` 故障不影响登录、对局、结算、统计与消息链路。

## 2. 配置开关

| 环节 | 默认（生产） | 开启方式 | 生效点 |
|------|--------------|----------|--------|
| 前端路由与入口 | 关闭 | 构建/运行时设置 `VITE_ENABLE_EXPERIMENTS=true` | `src/workbench/registry.ts#isExperimentalEnabled`、`buildRoutes.tsx` |
| 后端服务 | 不启动 | `docker compose --profile lab up -d lab-svc` | `typingGame/docker-compose.yml` |
| 本地 Java 启动 | 不启动 | 手动 `java -jar lab-svc/target/lab-svc-*.jar` | 见 `typingGame/README.md` |
| 冒烟检查 | 不检查 | `pwsh ./deploy/smoke.ps1 -IncludeLab` | `typingGame/deploy/smoke.ps1` |
| 网关路径 | 路由保留 | 随 `lab-svc` 部署自动可用 | `api-gateway/application.yml` |

> 生产构建必须保持 `VITE_ENABLE_EXPERIMENTS` 未设置或为 `false`；发布检查清单需确认构建产物中不存在 `/apps/lab` 路由。

## 3. 开启步骤（本地演示 / 实验环境）

1. 启动实验服务：`cd typingGame && docker compose --profile lab up -d lab-svc`；
2. 前端环境：在 `app-64/.env.local` 设置 `VITE_ENABLE_EXPERIMENTS=true` 后重启 `pnpm run dev`，或构建实验版前端；
3. 冒烟：`pwsh ./deploy/smoke.ps1 -IncludeLab`；
4. 关闭：移除环境变量并重新构建前端；`docker compose stop lab-svc`（或 `docker compose --profile lab down` 仅清理实验服务）。

## 4. 验证

| 验证项 | 期望 |
|--------|------|
| 生产构建启动台 | 不出现「群体智能实验室」入口 |
| 生产构建直链 `/apps/lab` | 落到 404（路由未注册） |
| 默认 Compose `docker compose config --services` | 不含 `lab-svc` |
| 默认冒烟 | 只检查网关 + 7 个核心服务 |
| 实验开启后 | `/apps/lab` 可访问，`/api/v1/lab/algorithms` 经网关可用 |

## 5. 边界与后续

- 实验室的算法目录、预设与实验快照仍保留在 `lab-svc`；若未来转为正式能力，需先补齐权限、数据归属与容量评估，再移除本隔离。
- 本隔离只约束"是否交付/启动"，不限制开发者本地运行；实验服务的问题按实验能力处理，不计入主线可用性。
