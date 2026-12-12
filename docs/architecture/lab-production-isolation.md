# 实验室与生产隔离声明（已废止）

> 状态：历史文档，原隔离策略已废止（2026-12-12）。范围：`lab-svc`（群体智能实验室）与前端 `/apps/lab`。

## 1. 现行结论

群体智能实验室已从「实验能力」提升为**正式子产品**：

- 启动台常显 `/apps/lab` 入口，与键域、IM、AI、文明树同级；
- `/apps/lab`、`/apps/lab/:algorithmId` 与旧路径 `/lab*` 别名始终注册，不再依赖任何环境变量；
- `lab-svc`（8086）随默认 `docker compose up -d` 启动，冒烟脚本默认检查；
- 原 `VITE_ENABLE_EXPERIMENTS` 前端开关、`experimental` 标记、`--profile lab` 启动方式与「生产默认不注册路由/不显示入口」的隔离策略全部废止。

## 2. 历史背景

2026-12-10 曾按 T22 执行「实验能力与生产隔离」：默认 Compose 栈不启动 `lab-svc`，前端用 `experimental` 标记与 `VITE_ENABLE_EXPERIMENTS` 控制路由和入口，冒烟用 `-IncludeLab` 可选检查，目的是避免未成熟的实验能力混入主线交付。

## 3. 现行边界

| 项 | 现行做法 |
|---|---|
| 启动台 | 实验室与文明树常显，与其它子产品同级 |
| 前端路由 | `/apps/lab`、`/lab*` 始终注册，无需环境变量 |
| 默认部署 | `docker compose up -d` 即包含 `lab-svc`（8086）与 `civ-svc`（8089） |
| 冒烟 | `smoke.ps1` 默认检查全部 10 个服务（网关 + 7 个核心微服务 + lab + civ） |
| 数据边界 | `lab-svc` 仍只写自己的 `typing_game_lab` schema，不读写训练、统计、社交等主线数据 |
