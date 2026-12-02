# 前后端无用代码扫描记录（2026-12-01）

> 背景：用户要求清理前后端项目中无用的代码文件。本次为全仓库只读扫描，列出候选清单与证据。
> **最终决定（用户确认）：以下全部候选均保留，本次未删除、未改动任何文件。** 本文档仅作留档，供日后需要时按清单执行。

## 扫描范围与方法

- 前端 `app-64/src`：全部 ts/tsx 文件的 import 引用图分析（含 lazy 动态 import；`workbench/registry.ts` 为静态 import，无字符串路径动态注册，孤岛判定可靠）。
- 后端 `typingGame`：426 个 Java 类全仓库交叉搜索（含 test 与配置文件）；Spring 框架实例化的类（`@Configuration` / `@Entity` / `@Controller` / `@Service` / `@Component`）与 JUnit 测试类不算死代码。

## 一、前端候选

| 文件 | 证据 | 删除风险 |
|---|---|---|
| `app-64/src/db/api.ts` | 全仓库 0 引用（含 test）；再导出 auth/user/game/stats/dictionary/social/ai/admin 8 域，`@/db/api` 已废弃，业务统一走 `@/services/*` | 低 |
| `src/hooks/use-debounce.ts` | 全仓库无引用 | 低 |
| `src/hooks/use-go-back.ts` | 全仓库无引用 | 低 |
| `src/types/index.ts` | 无任何 `from '@/types'` 导入；`@/types/game`、`@/types/database` 子路径不受影响 | 低-中 |
| `src/components/admin/CharacterGenerationConfigEditor.tsx` | 全仓库无引用 | 中 |
| `src/components/game/RoundDataDisplay.tsx` | 全仓库无引用 | 中 |
| `src/components/stats/DataAnalysisDashboard.tsx` | 全仓库无引用 | 中 |
| `src/components/ui/` 24 个孤岛（accordion、alert、aspect-ratio、breadcrumb、calendar、carousel、chart、checkbox、collapsible、command、drawer、form、input-otp、map、menubar、multi-select、navigation-menu、pagination、popover、progress、qrcodedataurl、resizable、sidebar、sonner、toggle-group、video） | 全仓库无 import，组件间亦互不引用；shadcn 脚手架整包惯例可能故意保留 | 低-中 |

`features/im` 全部 12 个文件均在引用图内，无文件级死代码。

## 二、后端候选

| 文件 | 证据 | 删除风险 |
|---|---|---|
| `libs/kernel/.../util/UUIDUtil.java` | 全仓库 java+配置无引用 | 低 |
| `libs/kernel/.../util/AvgMathUtil.java` | 同上 | 低 |
| `libs/kernel/.../util/GeometricIconGenerator.java` | 同上（97 行） | 低 |
| `libs/kernel/.../util/NormalDistributionLengthGenerator.java` | 同上（97 行） | 低 |
| `libs/kernel/.../dto/game/CharMonster.java` | 同上 | 低 |
| `libs/kernel/.../dto/game/GameConstant.java` | 同上 | 低 |
| `libs/kernel/.../dto/game/GameModeConfig.java` | 同上 | 低 |
| `libs/kernel/.../dto/game/GamePlayerPerformanceDTO.java` | 同上 | 低 |
| `libs/kernel/.../dto/model/UserModelAdaptLogDTO.java` | 同上 | 低 |
| `libs/kernel/.../enums/UserRole.java` | 全仓库无引用；但角色枚举属安全语义收敛处，可能预留 | 中 |
| `game-core-svc/.../support/util/WordCountUtil.java` | 无注解纯工具类，全仓库无引用（80 行） | 低-中 |

## 三、其他（git 跟踪状态问题，非代码删除）

| 项 | 现状 | 说明 |
|---|---|---|
| `.idea/` 11 个文件 | **正被 git 跟踪** | 违反 AGENTS.md「Never commit .idea/」；如清理应 `git rm --cached` 移出跟踪并补根目录 `.gitignore`（本地文件保留） |
| `logs/typing-game.log`、`typingGame/logs/typing-game.log` | 正被 git 跟踪 | 运行日志不应入库；同上方式清理 |
| `typingGame/typingGame.iml` | 磁盘存在，**未被跟踪** | 已被 `typingGame/.gitignore` 第 19 行 `*.iml` 正确忽略；IDEA 模块描述文件（IDE 自动生成），删了也会重新生成，无需处理 |
| `docs/` 下 8 个历史文档（admin-fix-plan / admin-fix-report / code-refactoring-plan / overnight-im-plan / function-implementation-audit / cloud-native-evolution-plan / typingGame/docs/smoke-report / docs/ui-redesign/*.html） | 历史一次性计划/报告/设计稿 | 是否归档或删除需人工确认，未处理 |

## 排除项（确认非死代码，勿删）

- 全部 Controller / ServiceImpl / `@Configuration` / `@Component` / Test 类（框架或 JUnit 实例化）
- kernel `GlobalExceptionHandler`：7 个服务主类 `scanBasePackages` 均含 `com.typinggame.common`，框架自动注册
- `deploy/docker/Dockerfile`：docker-compose 18 处引用
- `typingGame/DB/typing_word_game.sql`：AGENTS.md 指定的参考基线
- `deploy/*.ps1`：活跃门禁脚本（verify-migrations / smoke）

## 验证方式（日后若执行删除）

```powershell
# 前端
cd app-64; npm test; npm run build
# 后端
cd typingGame; mvn -o test
```
