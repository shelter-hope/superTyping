# 文档索引

> 这是 superTyping 的唯一文档入口，按 C1–C8 分类导航，每篇标注「现状 / 历史」状态：
> **现状** 描述当前代码与配置，可直接依据；**历史** 是被取代或已完成的快照/计划，仅作参考。
> 后端目录/分层/配置的唯一权威规范是 [backend-structure-spec.md](../typingGame/docs/backend-structure-spec.md)。

## 快速开始

| 目的 | 读什么 |
|------|--------|
| 跑起来（本地 / Docker） | 仓库根 [README.md](../README.md) |
| 后端目录、分层、依赖与内部接口约定 | [backend-structure-spec.md](../typingGame/docs/backend-structure-spec.md) |
| 微服务规范化改造进度 | [architecture/backend-structure-audit-and-plan.md](architecture/backend-structure-audit-and-plan.md) |
| 难度模型与公式 | [domain/math-model.md](domain/math-model.md) |
| 遗传算法与父本/变异 | [domain/genetic-algorithm.md](domain/genetic-algorithm.md) |

## C1 总览与需求

| 文档 | 内容 | 状态 |
|------|------|------|
| [overview/project-flow.md](overview/project-flow.md) | 注册、对局、结算流程（结构部分以 spec 为准） | 现状 |
| [overview/product-definition.md](overview/product-definition.md) | 产品定位、用户、指标、非目标与命名规则（一页纸） | 现状（已确认） |
| [overview/metrics-dictionary.md](overview/metrics-dictionary.md) | 统计指标字典：单位、公式、时间窗与唯一事实源 | 现状 |
| [app-64/docs/prd.md](../app-64/docs/prd.md) | 产品需求（前端目录就地保留） | 现状 |

## C2 架构与设计

| 文档 | 内容 | 状态 |
|------|------|------|
| [backend-structure-spec.md](../typingGame/docs/backend-structure-spec.md) | 后端目录/分层/配置唯一权威规范 | 现状 |
| [architecture/production-architecture.md](architecture/production-architecture.md) | 生产形态：网关、鉴权、可观测性、容量 | 现状 |
| [architecture/backend-structure-audit-and-plan.md](architecture/backend-structure-audit-and-plan.md) | 微服务规范化改造审计与路线 | 现状（进度） |
| [architecture/cloud-native-evolution-plan.md](architecture/cloud-native-evolution-plan.md) | 云原生演进路线（容器/配置中心/CI） | 规划 |
| [architecture/product-maturity-and-roadmap.md](architecture/product-maturity-and-roadmap.md) | 产品能力地图、成熟度评估、整合/分离清单与分阶段路线图（含 2026-12 最新提交进展） | 现状 + 规划 |
| [architecture/security-baseline.md](architecture/security-baseline.md) | 安全基线：配置密钥矩阵、默认账号、审计脱敏与上线检查清单 | 现状 |
| [architecture/privacy-and-data-retention.md](architecture/privacy-and-data-retention.md) | 个人数据清单、保留期限、用户权利、第三方流向与合规缺口 | 现状 + 待执行 |
| [architecture/lab-production-isolation.md](architecture/lab-production-isolation.md) | 实验室与生产隔离：原策略已废止，实验室并入默认栈与启动台 | 历史 |
| [architecture/code-structure-integration-plan.md](architecture/code-structure-integration-plan.md) | 代码级整合/分离清单、目标架构与可执行任务计划（含执行记录） | 现状 + 规划 |
| [architecture/design-patterns.md](architecture/design-patterns.md) | 设计模式落点清单（含校正段） | 历史 |
| [typingGame/README.md](../typingGame/README.md) | 后端模块、玩法、运行与存量凭证迁移 | 现状 |

## C3 领域与算法

| 文档 | 内容 | 状态 |
|------|------|------|
| [domain/math-model.md](domain/math-model.md) | 动态难度模型 v2 | 现状 |
| [domain/genetic-algorithm.md](domain/genetic-algorithm.md) | 遗传算法 v2 | 现状 |
| [domain/run-snapshot.md](domain/run-snapshot.md) | Lab 运行快照 | 历史快照 |

## C4 接口与联调

| 文档 | 内容 | 状态 |
|------|------|------|
| [api/frontend-backend-integration.md](api/frontend-backend-integration.md) | 前后端接口约定与错误码 | 现状 |
| [app-64/docs/API.md](../app-64/docs/API.md) | 前端侧接口说明 | 现状 |
| [archive/fullstack-audit-2026-12-02.md](archive/fullstack-audit-2026-12-02.md) | 路由/请求/API 契约全链路排查问题清单与修复建议 | 已修复 |
| [archive/fullstack-audit-fix-log-2026-12-02.md](archive/fullstack-audit-fix-log-2026-12-02.md) | 25 项全栈问题分阶段修复记录（编号/方案/验证） | 已完成 |
| [internal-call-map.md](../typingGame/docs/internal-call-map.md) | 内部服务调用图谱 | 现状 |

## C5 数据库

| 文档 | 内容 | 状态 |
|------|------|------|
| [数据库设计说明文档.md](../typingGame/DB/数据库设计说明文档.md) | 表结构设计说明 | 现状 |
| [cross-schema-foreign-keys.md](../typingGame/DB/cross-schema-foreign-keys.md) | 跨库外键说明 | 现状 |

## C6 部署与运维

| 文档 | 内容 | 状态 |
|------|------|------|
| [README.md](../README.md) | 快速启动、环境要求、校验命令 | 现状 |
| [smoke-report.md](../typingGame/docs/smoke-report.md) | 部署冒烟报告 | 现状 |
| [observability.md](../typingGame/docs/observability.md) | 指标端点、Prometheus 抓取与告警、Loki 集中日志、Grafana 看板与排查顺序 | 现状 |
| [guides/deploy-and-release.md](guides/deploy-and-release.md) | 多环境部署、SemVer 版本规则、按需发布流程、发布清单与回滚步骤 | 现状 |

## C7 前端 UI 与接入手册

| 文档 | 内容 | 状态 |
|------|------|------|
| [app-64/README.md](../app-64/README.md) | 前端结构、脚本、路由、请求层 | 现状 |
| [frontend/app-integration-guide.md](frontend/app-integration-guide.md) | 新应用接入 SOP（权威，含远程应用桥） | 现状 |
| [frontend/ui-redesign.md](frontend/ui-redesign.md) | UI 设计系统与文案规范（术语、语气、句式模板、标点） | 现状 |
| [frontend/app-manifest.md](frontend/app-manifest.md) | Manifest 契约初稿（已被 SOP 取代） | 历史 |
| [frontend/extension-playbook.md](frontend/extension-playbook.md) | 扩展演练初稿（已被 SOP 取代） | 历史 |

## C8 历史归档

| 文档 | 内容 | 状态 |
|------|------|------|
| [archive/backend-architecture.md](archive/backend-architecture.md) | 旧单体时代描述（`/typingWord` 前缀），勿据此开发 | 历史 |
| [archive/code-refactoring-plan.md](archive/code-refactoring-plan.md) | 重构计划（文末含校正段） | 历史 |
| [archive/function-implementation-audit.md](archive/function-implementation-audit.md) | 功能清单快照 | 历史 |
| [archive/admin-fix-plan.md](archive/admin-fix-plan.md) | 后台修复计划 | 历史 |
| [archive/admin-fix-report.md](archive/admin-fix-report.md) | 后台修复报告 | 历史 |
| [archive/overnight-im-plan.md](archive/overnight-im-plan.md) | IM 通宵改造计划（已落地） | 历史 |
| [archive/architecture-migration-notes.md](archive/architecture-migration-notes.md) | 迁移备注 | 历史 |
| [archive/workbench-evolution-plan.md](archive/workbench-evolution-plan.md) | workbench 演进计划 | 历史 |
| [archive/im-major-upgrade-plan.md](archive/im-major-upgrade-plan.md) | IM 大版本升级计划 | 历史 |
| [archive/dead-code-scan-2026-12-01.md](archive/dead-code-scan-2026-12-01.md) | 死代码扫描报告 | 历史 |
| [archive/session-history-recovered-2026-12-11.md](archive/session-history-recovered-2026-12-11.md) | 账号切换后会话历史恢复记录（仅追溯，非产品文档） | 历史 |
| [archive/项目公共约束.md](archive/项目公共约束.md) | 前后端开发约束（已并入 project-rules.md） | 历史 |
| [archive/AI通用公共组件编码约束规范.md](archive/AI通用公共组件编码约束规范.md) | 公共组件编码约束（已并入 project-rules.md） | 历史 |

## C9 手册与验收

| 文档 | 内容 | 状态 |
|------|------|------|
| [guides/user-manual.md](guides/user-manual.md) | 用户手册：账号、训练闭环、档案、词库、目标、AI、社交、导出与常见问题 | 现状 |
| [guides/operations-manual.md](guides/operations-manual.md) | 运营手册：系统边界、启停、发布、监控巡检、规则灰度、故障处置与例行任务 | 现状 |
| [guides/acceptance-cases.md](guides/acceptance-cases.md) | 验收用例集：认证、训练、统计、导出、AI、社交、后台权限、隔离与恢复 | 现状 |
| [guides/backup-and-recovery.md](guides/backup-and-recovery.md) | 备份/容灾/回滚手册：备份策略、恢复步骤、应用回滚与季度演练 | 现状 |

## 写作约定

- 新文档按 C1–C8 放入对应分类目录；先改主题文档，不新增「阶段 N」式补丁文档。
- 结构或接口变更时，同步更新 [backend-structure-spec.md](../typingGame/docs/backend-structure-spec.md) 与审计计划状态表。
- 每篇文档头部统一标注「现状 / 历史」状态，与本文索引一致。
- 命令必须在本机跑通；脚本一律 UTF-8 **带 BOM**（Windows PowerShell 5.1 解析要求）。
