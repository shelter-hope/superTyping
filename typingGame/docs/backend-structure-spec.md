# 后端结构与开发规范（P0 基线）

> 生效日期：2026-10-30
> 配套方案：[后端结构审计与改造方案](../../docs/architecture/backend-structure-audit-and-plan.md)
> 本文是后端目录、分层和配置的**唯一权威**规范；通用要求、验收和例外记录见[项目规则](../../.trae/rules/project-rules.md) §1.2、§23。第 9 节是迁移记录，不覆盖现行要求。

## 1. 适用范围

`typingGame/` 下所有 Maven 模块：1 个父 POM、2 个公共库（`libs/kernel`、`libs/security`）、10 个可启动服务（api-gateway、user-svc、auth-svc、game-core-svc、ai-svc、chat-svc、dict-svc、lab-svc、civ-svc、admin-svc）。

## 2. 目录布局（目标态）

```
typingGame/
├── pom.xml                     # 聚合父 POM（packaging=pom）
├── libs/                       # 只放库，不放可启动服务（P1 已落地）
│   ├── kernel/                 # DTO、枚举、工具、VO、ResultMessage/BusinessException、全局异常、Admin 过滤器、IM 契约；kernel 不含任何 JPA 实体，实体一律归属具体服务
│   ├── security/               # JwtTokenProvider、JwtAuthenticationFilter、TokenRevocation
│   └── testing/                # 测试基类（可选）
├── services/                   # 9 个可启动服务（P2 迁移完成后使用；当前仍在根目录）
├── deploy/
│   ├── docker-compose.yml      # 中间件 + 服务
│   ├── docker/Dockerfile       # 通用服务镜像（ARG SERVICE）
│   └── gateway/                # 网关路由与 Nacos 覆盖说明
├── <svc>/src/main/resources/db/migration/V1__init.sql   # 各服务 Flyway 脚本（P4，由 DB/typing_word_game.sql 切分）
├── docs/
└── DB/                         # 历史手工 SQL（P4 后归档只读）
```

**过渡态说明**：P2/P3 已完成实体与包结构收口，但服务目录仍在 `typingGame/` 根下（未迁入 `services/`）。目录迁移属可选项：动它要同步父 POM `<modules>`、各服务相对路径与 IDEA 模块，收益低、风险中，暂不强制。任何新模块都必须先决定自己属于 `libs/` 还是服务。

**schema 现状（P4）**：9 个 schema，每个服务只连自己的库，`ddl-auto=validate`，表结构变更只能通过各自 `db/migration` 下的 Flyway 脚本。原 `DB/typing_word_game.sql` 保留为全库单文件基线（人工查阅/应急建库用，不再由服务执行）；`DB/00-create-schemas.sql` 建 9 个空 schema；跨 schema 外键 21 条已降级为逻辑引用，清单见 `DB/cross-schema-foreign-keys.md`。

| 服务 | schema | 表数 |
| --- | --- | --- |
| user-svc | `typing_game_user` | 6 |
| game-core-svc | `typing_game_game` | 24 |
| chat-svc | `typing_game_chat` | 7 |
| dict-svc | `typing_game_dict` | 4 |
| ai-svc | `typing_game_ai` | 2 |
| lab-svc | `typing_game_lab` | 3 |
| civ-svc | `typing_game_civ` | 3 |
| admin-svc | `typing_game_admin` | 1 |
| auth-svc | `typing_game_auth` | 1 |

## 3. 服务内部分层（统一 7 包模板）

服务按以下七类职责分层，不要求创建空包（如网关无 JPA 层）；game-core 的领域分包例外见 §3.3：

```
com.typinggame.<svc>/
├── <Svc>Application.java
├── controller/     # HTTP 入口：参数校验、取登录态、调 service、返回 dto
├── service/        # 业务逻辑、事务边界、跨 repository 编排
│   └── impl/       # service 实现（有接口就必须放在这里）
├── repository/     # Spring Data JPA 接口，只做数据访问
├── entity/         # 本服务拥有的 JPA 实体，@Entity 必须在本包内
├── dto/            # 本服务的请求/响应对象
├── config/         # @Configuration、Bean、SecurityConfig、WebMvc 配置
└── support/        # 服务内部支撑：client（跨服务调用）、exception、mapper、util
```

### 3.1 各包职责与禁止事项

| 包 | 放什么 | 禁止什么 |
|---|---|---|
| `controller` | `@RestController`、`@RequestMapping`、参数校验、返回 dto | 直接依赖 `repository`；返回 `entity`；写业务分支 |
| `service` | 业务逻辑、事务、编排 | 依赖 `controller`；吞异常不记录 |
| `repository` | `JpaRepository`、`@Query` | 依赖 `service`/`controller`；写业务判断 |
| `entity` | `@Entity` 类、表映射 | 出现在 controller 签名里；当作接口返回体 |
| `dto` | request/response record 或 VO | 携带 JPA 注解；跨服务复用 |
| `config` | Bean、Security、Web、Jackson 配置 | 业务逻辑 |
| `support` | `*Client`（跨服务调用）、服务内异常映射、mapper | 领域逻辑的公共出口（公共逻辑放 `service`） |

### 3.2 依赖方向（允许）

```
controller → service → repository → entity
     ↓           ↓
    dto        support（client / exception / mapper）
config → 任意（仅声明 Bean）
entity ← 仅 repository / service / config / support
```

反方向一律禁止；由 ArchUnit 规则在 `mvn test` 中强制。

### 3.3 game-core-svc 领域分包（平台化 P3 新增）

game-core-svc 在 7 包模板之上按业务领域二次分包：五个领域各自持有 `controller / service(+impl/admin/rule/word) / repository / entity / dto`；跨域聚合能力（InternalAdmin、InternalPlayerData、ConfigAdmin、PartialUpdate）与 `config` / `support` / `Application` 留在服务根包，构成 shared 层：

```
com.typinggame.game/
├── GameCoreServiceApplication.java
├── config/  support/                       # shared：配置与跨服务 client
├── controller/  service/(impl|admin)/      # shared：InternalAdmin、InternalPlayerData、ConfigAdmin、PartialUpdate
└── domain/
    ├── game/          # 对局与怪物：GameConfig/GameRound/兼容壳 GameController/GameRuleAdmin/InternalBootstrap + rule/word
    ├── record/        # 对局记录：GameRecord*、RecordAdminService
    ├── stats/         # 字符统计与错误分析：Stats/CharacterStats/KeyConfusion/ConfusionAdmin
    ├── leaderboard/   # 排行榜
    └── model/         # 难度模型与自适应参数
```

规范（由 `ArchitectureTest` 的领域断言强制，仅 game-core-svc 持有）：

- 领域间**只准经对方域的 service 接口调用**，禁止直连他域 `repository`；
- domain 切面内任何非 controller 类不得依赖任何 domain 的 `controller` 层；
- shared 层不归属任何域，不受切面约束，但仍受 7 包模板分层规则约束；
- 领域分包只影响包结构，**对外 HTTP 路径、网关路由、服务端口全部不变**。

存量例外：以下跨域 repository 直连是结算/统计/建模链路的现实数据依赖，登记在 `ArchitectureTest#CROSS_DOMAIN_REPOSITORY_WHITELIST`（白名单只允许缩短：收敛一条改走 service 接口，即删除对应一行）：

| 方向 | 边 | 收敛方向 |
|---|---|---|
| record→leaderboard | GameRecordServiceImpl → GameLeaderboardEntryRepository | 结算落榜经 LeaderboardService 接口 |
| record→game | GameRecordServiceImpl、GameRecordPostProcessServiceImpl → MonsterDataRepository / GameRoundRepository / StringParentRepository | 结算读对局上下文经 game 域接口 |
| record→model | GameRecordPostProcessServiceImpl → ModelInitParamsRepository / UserModelAdaptLogRepository / UserModelParamsRepository | 自适应写参数经 DifficultyModelService |
| record→stats | RecordAdminService → CharacterStatsRepository | 管理端修补经 stats 域接口 |
| game→model | UserBootstrapServiceImpl → ModelInitParamsRepository / UserModelParamsRepository；GameRoundServiceImpl → UserModelAdaptLogRepository | 引导初始化与对局写入经 model 域接口 |
| stats→record | StatsServiceImpl → GameRecordRepository | 趋势计算经 GameRecordService 接口 |
| model→game | DifficultyModelServiceImpl → SystemMonsterCommoConfigRepository | 建模读配置经 game 域接口 |

另有两条**实体级外键边**不在白名单断言范围（属 JPA 数据模型，调整涉及表结构）：`game.entity.MonsterData → record.entity.GameRecord`、`model.entity.UserModelAdaptLog → record.entity.GameRecord`（均为 `@ManyToOne`）。

### 3.4 kernel 管理与瘦身评审机制（平台化 P3 新增）

**职责边界**：kernel 只承载三类内容——

1. 跨服务契约：DTO / VO / 枚举，准入条件是**至少 2 个服务实际引用**；
2. 横切设施：`AdminFilter` / `AdminPageSupport`（JPA Specification 构建工具）、`BusinessException` / `GlobalExceptionHandler`（经各服务 `scanBasePackages` 扫描生效，无显式 import）；
3. 不含：JPA 实体、业务组件（`@Service` / `@Repository` / `@Controller` / `@RestController`）、对任何服务模块的反向依赖。

**新增内容门禁**（`KernelArchitectureTest` 三条断言常驻 `mvn test`，另配人工流程）：

- 自动门禁：kernel 内禁 `@Entity`、禁业务组件注解（`@RestControllerAdvice` 的全局异常处理器为例外）、禁依赖 `com.typinggame.(user|auth|game|chat|dict|ai|lab|admin)..`；
- 人工流程：新增 kernel 类必须在提交说明中列出使用方服务清单；仅 1 个服务使用的契约不得进 kernel（放该服务 `dto` 包），出现第二个消费方时再上移。

**瘦身评审机制**（重大改动时或定期执行，结论登记于本节）：

- 盘点方法：扫描各服务对 `com.typinggame.(common|dto|enums|util|vo)` 的 import，统计每类被多少服务引用；组件扫描类（如 `GlobalExceptionHandler`）单独确认；
- 分级处置：0 引用 = 删除；1 服务引用 = 登记为迁回所属服务的收敛候选；≥2 服务 = 保留；
- 依赖评审：kernel 依赖仅保留代码实际所需；**运行时传递依赖不得由 kernel 供给**（服务连接 MySQL、暴露指标等依赖必须各服务 pom 自声明）。

**评审记录（2026-12，P3 执行）**：

| 盘点项 | 结论 | 处置 |
|---|---|---|
| 6 个横切/异常/IM 契约类（ResultMessage、AdminFilter、AdminPageSupport、BusinessException、ImContracts、PresenceKeys） | 保留 | 引用服务 2-8 个 |
| GlobalExceptionHandler | 保留 | 8 服务组件扫描生效 |
| 11 个跨服务 DTO（UserProfileDTO、Dictionary 系 4 个、GameRecordSummaryDTO、WeakCharDTO、DailyStatsUpdateDTO、UserGameSummaryDTO、UserProfilesQueryDTO） | 保留 | 引用服务 2-5 个 |
| BCryptUtil、枚举 CharType / ConversationType / MonsterType / ParamType | 死代码 | 本次删除（全仓零引用；密码哈希实际使用 auth-svc 的 `BCryptPasswordEncoder`） |
| 30 个单服务 DTO（dto.ai 全部、dto.auth 全部、dto.dictionary.DictionaryCreateDTO、dto.friend 全部、dto.game 12 个、dto.leaderboard、dto.message 2 个、dto.stats 除 WeakCharDTO 外 10 个、dto.user 4 个单服务部分） | 登记收敛 | 契约暂留 kernel（前端 JSON 契约不受包路径影响，迁移纯编译期收益），待对应服务演进时迁回 |
| 枚举 GameMode / FriendRelationStatus / ReadStatus | 登记收敛 | 各仅 1 服务引用，同上 |
| kernel pom：mapstruct(+processor)、jbcrypt | 无引用依赖 | 本次删除 |
| kernel pom：data-jpa | 保留 | AdminFilter 需要 JPA criteria / Specification |
| kernel pom：mysql-connector-j、micrometer-prometheus、logstash（runtime 传递） | 待收敛 | 7-8 个服务靠 kernel 传递获取，移除前须各服务 pom 自声明并跑 smoke 验证；触发式处理（下次动对应服务或单独提交） |

## 4. 已落地的 ArchUnit 护栏

每个服务（含 api-gateway）都有 `src/test/java/com/typinggame/archtest/ArchitectureTest.java`，扫描 `com.typinggame` 并强制以下规则（规则通过 `allowEmptyShould` 容忍「本服务没有该层」的情况）：

1. `controller` 不得依赖 `repository`；
2. `controller` 不得依赖 `entity`（出站用 dto/view / Map 快照，含 InternalAdmin）；
3. `service` 不得依赖 `controller`；
4. `repository` 不得依赖 `service` / `controller`；
5. 所有 `@Entity` 类必须位于 `..entity` 包（`api-gateway` 不引入 JPA，其版本不含本条，其余 9 个服务完全相同）；
6. `controller` / `service` 不得依赖 `RestTemplate`（跨服务 HTTP 封装在 `support.client.*Client`）；
7. 仅 game-core-svc：domain 切面内非 controller 类不得依赖任何 domain 的 `controller` 层（领域分包门面隔离，见 3.3 节）；
8. 仅 game-core-svc：跨域 `repository` 直连必须登记在 `CROSS_DOMAIN_REPOSITORY_WHITELIST` 白名单（见 3.3 节），白名单外新增直接失败。

后续阶段追加（见第 9 节）：
- P2：禁止跨服务 `com.typinggame.<其它服务>` 编译期依赖（由独立 `arch-tests` 模块检查，因为单服务 classpath 看不到其它服务）；
- P3：禁止 `common` 包被新代码引用。

## 5. 配置规范（所有服务一致）

| 文件 | 内容 | 是否随 profile 变化 |
|---|---|---|
| `application.yml` | 端口、context-path、服务名、`spring.profiles.default: local`、`config.import`、服务自身业务配置项 | 否 |
| `application-local.yml` | 本地连接：MySQL、Redis、Nacos discovery 地址（带 `${ENV:默认值}`） | 是 |
| `application-dev.yml` | 开发/联调环境差异（**只写与 local 不同的键**） | 是 |
| `config/config.properties` | Nacos namespace/ip、JWT、Redis database、安全开关、日志级别、management | 否（可用 `${ENV:默认}`） |
| `config/jdbc.properties` | 数据源类型、Druid 参数、JPA ddl-auto、方言 | 否 |

规则：

- 不允许把连接串、密码、JWT secret 内联在 `application.yml`；
- 不允许某服务单独使用「全部内联」的配置方式（`lab-svc` 已在 P0 统一）；
- profile 文件不重复整段路由/整段 datasource，只写差异；
- 新增环境变量必须带默认值（`local` 可直接启动）；
- 安全白名单固定：`/actuator/health`、`/actuator/health/**`、`/actuator/info` 放行，其余 actuator 端点不放行；`management.endpoints.web.exposure.include` 只开 `health,info`（`config/config.properties` 已统一），不得写成 `/actuator/**` 全放行。

## 6. 数据边界

- **一张表只有一个写归属服务**（归属表见方案第 3.4 节）。其它服务只能通过 API 读，禁止 `@EntityScan` 其它服务的实体、禁止在别的服务写 `@Query` 更新该表；
- 迁移期（P0–P2）禁止新增跨服务实体引用；新增跨服务读取必须走 `support/client`；
- 跨服务调用统一用 `support/client/` 下的 `*Client`：显式超时（连接 1s / 读 3s）、最多 1 次重试、失败返回降级值并记录日志；
- Client 示例：[GameCoreClient](../ai-svc/src/main/java/com/typinggame/ai/support/client/GameCoreClient.java) 封装 ai-svc 对 game-core 内部读接口的调用；调用方不连接对方的库。
- DB 示例：[lab-svc 的 V1 基线](../lab-svc/src/main/resources/db/migration/V1__init.sql) 只建本服务的表。变更时在同目录新增版本化 Flyway 脚本，保持 `ddl-auto=validate`，用[空库迁移检查](../deploy/verify-migrations.ps1)验证。

## 7. 网关与 API 契约

- 对外统一前缀 `/api/v1/**`，前端与网关之间的路径**不随内部目录调整而变化**；
- 过渡期网关仍使用 `PrefixPath=/<svc>` 与各服务 `context-path` 配对，P2 去掉 context-path 后改为直转；
- 路由表**只维护一份**（各服务的 `application.yml`），profile 文件只放地址与 CORS 默认值；
- 新接口必须补 `springdoc` 注解；内部管理端点固定 `/api/v1/internal/admin/**`，由 `admin-svc` 聚合。

### 7.1 接口文档（springdoc）

- 8 个 Web 服务已引入 `org.springdoc:springdoc-openapi-starter-webmvc-ui`（父 POM 统一版本 `springdoc.version`），网关用 `springdoc-openapi-starter-webflux-ui`；
- 直连服务可访问 `GET /<context-path>/v3/api-docs`（如 `http://127.0.0.1:8081/user-svc/v3/api-docs`）；`swagger-ui` 仅建议本地调试时打开（`springdoc.swagger-ui.enabled=false` 默认关闭，生产环境保持关闭）；
- 服务间内部接口（`/api/v1/internal/**`）统一打 `@Tag(name = "internal", description = "服务间内部接口（网关对 /internal/ 返回 404）")`，不对外作为公开契约；
- 网关不聚合文档：每个服务的 spec 独立生成，团队按需在本地拉取或后续单独搭文档站。

## 8. 测试要求

- 每个服务至少：1 个 `ArchitectureTest` + controller 层测试 + 关键 service 测试；
- `ai-svc` 当前 0 测试，P2 前补齐基础用例；
- 新增/修改接口必须带对应 service 单测或 controller 测试；
- 后端验收在 `typingGame/` 运行 `mvn -o test`（含 §4 分层测试）；前端、迁移与部署改动按项目规则 §1.2 执行对应检查。

## 9. 迁移状态（P0–P3 已完成）

已完成：

- 本文档（规范权威）；
- 父 POM 统一 ArchUnit 版本与依赖；
- 8 个服务加入相同的 `ArchitectureTest`；
- `lab-svc` 配置拆分为 `application.yml` + `application-local.yml` + `config/config.properties` + `config/jdbc.properties`；
- 修复部署入口：删除根目录失效 `Dockerfile`，新增 `deploy/docker/Dockerfile`（`ARG SERVICE`）；`docker-compose.yml` 增加 `user-svc` 服务样板；
- 网关路由合并为单份 `application.yml`，local/dev 只保留地址与 CORS；
- `.trae/rules/project-rules.md`（原「项目公共约束」）改为引用本文件。

后续：

- ~~**P1**：`common` 拆为 `libs/kernel` + `libs/security`~~（**已完成**：包名保持 `com.typinggame.*` 不变，8 个服务改为同时依赖 `typing-game-kernel` 与 `typing-game-security`；删除 `common/observability` 死代码与未被使用的 `SecurityConfigBase`）；
- ~~**P2**：实体/DTO/repository 按表归属迁回各服务~~（**已完成**，见 §9.1：11 刀切片，kernel 只剩 DTO/枚举/工具，跨服务一律走 `/api/v1/internal/**`）；
- ~~**P3**：按第 3 节统一包结构~~（**已完成**，见 §9.2：8 个模块全部收敛到 7 包模板）；
- **P4**：分 schema + Flyway + 每服务 Dockerfile + compose 全栈（**P4-1/P4-2/P4-3 已完成**：8 份 `V1__init.sql`、Flyway 接入 + `ddl-auto=validate`、compose 全栈 + `deploy/smoke.ps1`；待做 P4-4 空库迁移门禁与 P4-5 网关路由仓库化）；
- **P5**：springdoc + 重写 `docs/backend-architecture.md`。

### 9.1 P2 进度（按域分刀，每刀一次提交）

已完成（实体归属 + 跨服务读写改走内部 api + 本模块编译/测试全绿）：

| 切片 | 迁到 | 服务侧配套改动 |
| --- | --- | --- |
| leaderboard | `com.typinggame.game.entity.LeaderboardEntry` | game-core 的 `@EntityScan` 增加自有实体包 |
| AI 消息 | `com.typinggame.ai.entity.AiChatMessage/AiConversation` | ai-svc 同上；其余服务已无旧 FQN 引用 |
| 聊天消息 | `com.typinggame.chat.entity.FriendChatMessage/UserConversation/ChatAttachment/SystemNotification` | chat-svc 同上；`FriendRelation` 已迁入 user-svc |
| 用户配置/快照 | `com.typinggame.user.entity.UserAppConfig/UserInfoSnapshot` | user-svc 同上 |
| 词库 | `com.typinggame.dict.entity.CustomDictionary/SystemDictionary/DictionaryWord/SystemDictionaryWord` | dict-svc 新增内部接口 `POST /api/v1/internal/dictionaries/{ids,words,practice}`；game-core 删除 4 个 `Game*Dictionary*Repository` 与 `JpaWordSource`，改用 `HttpWordSource`（读）与 `DictionaryPracticeClient`（结算写回），`WordSource` 端口语义不变 |
| 好友关系 | `com.typinggame.user.entity.FriendRelation` | user-svc 新增 `GET /api/v1/internal/friends/ids`；chat-svc 删除 `FriendRelationRepository` 与 `JpaCanMessageAdapter`，改由 `UserSvcCanMessageAdapter`（鉴权）与 `UserSvcFriendsClient`（好友 ID 列表）远程获取，`chat.friends.auth-mode` 固定为 `user-svc` |
| 对局/配置/模型（仅 game-core 使用） | `com.typinggame.game.entity.` 下的 `GameRound`、`GameSession`、`MonsterAttempt`、`MonsterData`、`MonsterParentRelation`、`StringParent`、`ConfigTemplate`、`GameRuleConfig`、`SystemCharacterTypeConfig`、`SystemMonsterCommoConfig`、`SystemMonsterTypeConfig`、`SystemParam`、`ModelConstant`、`UserModelAdaptLog` | 纯机械迁移（仅 game-core 引用），`@EntityScan` 复用已加的 `com.typinggame.game.entity` |
| 对局记录 / 字符统计（ai-svc 只读） | `com.typinggame.game.entity.GameRecord`、`com.typinggame.game.entity.CharacterStats` | game-core 新增内部接口 `GET /api/v1/internal/player-data/{game-records,weak-chars}`（返回 kernel 的 `GameRecordSummaryDTO` / `WeakCharDTO`）；ai-svc 删除 `GameRecordRepository` 与 `CharacterStatsRepository`，改由 `GameCoreClient`（RestTemplate，2s/3s 超时，失败空结果 + WARN）读取 |
| 用户后台配置（user-svc 管理端只读） | `com.typinggame.game.entity.UserGameModeConfig/UserMonsterConfig/UserModelParams` | game-core 新增内部管理接口 `GET /api/v1/internal/admin/{user-game-mode-configs,user-monster-configs,user-model-params}`；`admin-svc` 的 `AdminRoutes` 三处前缀改指 `game-core-svc`；user-svc 删除 3 个对应端点/服务方法与 7 个仓储（3 个在用 + 4 个死代码） |
| 用户档案（跨服务只读/回写） | `com.typinggame.user.entity.UserInfo` | user-svc 新增内部接口 `GET /api/v1/internal/users/{id}`、`POST /batch`、`GET /ids`、`GET /{id}/exists`、`POST /{id}/game-summary`；game-core/ai/chat 删除 `UserInfoRepository` 与 `GameUserInfoRepository`，改由各服务 `support/UserProfileClient` 读取/回写（失败降级 + WARN）；`UserModelAdaptLog`/`UserGameModeConfig`/`AiChatMessage`/`AiConversation` 的 `@ManyToOne UserInfo` 改为 `user_id` 标量列，排行榜不再 join `user_info` |
| 每日统计（game-core 写、user-svc 读） | `com.typinggame.user.entity.UserDailyStats` | user-svc 新增内部接口 `POST /api/v1/internal/users/{id}/daily-stats`，场次累加、加权均值、峰值判定与日期归并全部在 user-svc 内完成；game-core 删除 `GameUserDailyStatsRepository`，改为 `UserProfileClient.upsertDailyStats`（失败仅 WARN），`statDate` 字段由 `Date` 收敛为 `LocalDate` |

跨服务读改的统一约定（本轮固化）：

- 内部接口路径固定 `/api/v1/internal/**`，由目标服务 `SecurityConfig` 显式放行，网关侧对 `/internal/` 路径一律 404（`GatewayGuardFilter`），只允许服务间直连；
- game-core 的直连地址取 `@Value("${game.dict.base-url:http://dict-svc/dict-svc/api/v1/internal/dictionaries}")`，生产可通过环境变量覆盖；
- 读取类调用失败按「空结果 + WARN」降级，结算类写入失败只记录告警，不允许拖垮主流程；
- 每个切片都在本模块 `mvn -o test` 全绿后再进入下一刀；父 POM 全量 `mvn -o test` 为合并门禁。

剩余：`libs/kernel` 只剩跨服务共享的 DTO（`com.typinggame.dto.**`）、枚举与工具，已无实体与仓储；`SystemMonsterConfig`/`GameCharTypeConfig`/`SystemGameModeConfig`/`ModelInitParams` 已在 game-core，只有 game-core 引用。**P2 全部切完**，表结构基线已合并为 `typingGame/DB/typing_word_game.sql` 单文件（44 张表），旧增量脚本已删除。

### 9.2 P3 进度（7 包模板收口，每个服务一次提交）

| 服务 | 收口动作 | 验证 |
| --- | --- | --- |
| user-svc | `im` → `support.im`（`FriendEventPublisher`）；`security` → `service.security`（`UserDetailsServiceImpl`）；实现类统一进 `service.impl` | `mvn -o test -pl user-svc` 27 例 |
| game-core-svc | `admin` → `service.admin`；`rule` → `service.rule`；`util` → `support.util`；`word` 拆为 `service.word`（`WordSource` 端口、绘制）与 `support.client`（`HttpWordSource`、`DictionaryPracticeClient`）；12 个 `*Impl` → `service.impl` | `mvn -o test -pl game-core-svc` 50 例 |
| ai-svc | P2 时已对齐 7 包，本轮无搬迁 | 4 例 |
| chat-svc | `application` → `service.application`；`im` → `support.im`；`storage` → `support.storage`；`friends` 拆为 `service.friends`（`CanMessageGuard`/`CanMessagePort`）与 `support.client`（`UserSvcCanMessageAdapter`/`UserSvcFriendsClient`）；`*Impl` → `service.impl`；`MessagePolicy`/`ImEventBus` → `service.im`（业务策略与下行端口），`support.im` 只留传输适配 | 35 例 |
| dict-svc | `dictionary` → `support.dictionary`；4 个 `*Impl` → `service.impl` | 7 例 |
| lab-svc | `boids` → `service.boids` | 13 例 |
| admin-svc | P2 时已对齐 7 包，本轮无搬迁 | 9 例 |
| api-gateway | `limit` → `support.limit`（`GatewayGuardFilter` 同步改引用） | 4 例 |

测试类随主代码同步迁移（`service.impl`、`support.*` 下的测试目录一一对应），所有模块 `mvn -o test` 全绿。



## 10. 注释约定（意图注释）

与仓库根目录 `.trae/rules/project-rules.md` §9.1、`AGENTS.md`「Intent comments」一致。后端新增或实质改动的代码必须：

- 类 / 模块文件头用中文写清职责与边界；
- 公开 Controller 接口说明用途、鉴权前提、关键副作用；
- `support.client` / `/api/v1/internal/**` 写明对端服务与失败降级；
- 算法与非显然分支写清「为什么」，禁止复述代码字面逻辑。

Controller **不得**在方法签名中返回 `entity`；应返回本服务 `dto` 或 `libs/kernel` 中的跨服务 DTO。

## 11. 提交与评审检查清单

- [ ] 新类符合 §3 分层；game-core 遵守 §3.3 领域边界；
- [ ] controller 不返回 entity、不注入 repository；
- [ ] 没有新增跨服务实体引用；
- [ ] 配置只改对应文件，不内联连接串；
- [ ] 新增表/字段同时提交 SQL；
- [ ] 意图注释符合第 10 节；
- [ ] 已通过 §8 的适用检查；
- [ ] `ArchitectureTest` 未被跳过或删除。
