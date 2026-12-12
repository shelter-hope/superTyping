# ⌨️ 键域（KeyDom）

<div align="center">
  <h1>键域（KeyDom）</h1>
  <p>不是刷题库的打字练习：每一局都由你自己的错字，进化出下一局。</p>
  <p><sub>工程名：superTyping</sub></p>
</div>

---

## 目录

- [项目简介](#项目简介)
- [架构说明](#架构说明)
- [技术栈](#技术栈)
- [项目结构](#项目结构)
- [快速启动](#快速启动)
- [配置与环境变量](#配置与环境变量)
- [服务与接口](#服务与接口)
- [核心特性](#核心特性)
- [本地账号](#本地账号)
- [开发与校验](#开发与校验)
- [文档索引](#文档索引)
- [许可证](#许可证)

---

## 项目简介

键域（KeyDom）是一个用「打怪」形式做打字训练的中文网页游戏。它没有固定题库：每一局出现的字符，都是根据你上一局的表现算出来的。

一局里，屏幕上会落下由字符组成的怪物，你要在它靠近前把字准确打出来。存活时长、消灭耗时和出错次数会被记录下来，成为下一轮的出题素材——从表现最好的几个字符串里切片重组（遗传），再把其中一部分替换成你个人最常打错的字（定向变异），难度系数 `Dₜ` 则跟着「准确率相对 85% 的偏差」自动收紧或放宽。练得越久，题目越像专门为你准备的。

围绕这个核心循环，项目还提供了：

- **看得见的进步**：字符级速度与错误统计、趋势曲线和训练建议，直接指出「哪几个字拖了后腿」，而不是只给一个总分
- **三种对局模式**：无尽适应（核心，难度与题目随表现变化）、词源界定（围绕指定词库出题）、限时冲刺（固定时间内压缩输出）
- **社交与陪练**：好友申请、拉黑、一对一私聊和群聊，支持文本、表情、图片、文件与 2 分钟内撤回
- **AI 教练**：读得到你的真实对局与字符分布，可以问「这周该练什么」「准确率卡在 70% 怎么破」，会话与历史都有留存
- **群体智能实验室**：把不同参数和算法放进同一张实验台对跑，直观比较各自的进化效果

工程上，前端是一个可插拔的应用工作台（功能以应用清单注册，支持接入独立部署的 iframe 应用），后端按领域拆成 8 个核心 Spring Boot 微服务（文明树为独立子产品 `civ-svc`），统一经 API 网关访问，每个服务独占自己的数据库 schema。想直接跑起来看效果，跳到 [快速启动](#快速启动)。

---

## 架构说明

前端只访问 API 网关。网关按路径把请求转到对应服务，并补上该服务的 `context-path`。领域服务之间的管理数据通过 `/api/v1/internal/admin/**` 内部接口交换，`admin-svc` 不直接写领域规则。

认证独立成 `auth-svc`（8088）：登录凭证表 `auth_credential`、JWT 签发与吊销、工作台票据签发/代换都在这里，`user-svc` 只保留资料、配置与好友关系。图里只画了核心五个服务，另有 `auth-svc`(8088)、`lab-svc`(8086)、`dict-svc`(8087)，端口与健康检查见下表。

```
┌─────────────────────────────────────────────────────────────┐
│                      前端 (app-64)                          │
│  React 18 + TypeScript + Vite 5 + Tailwind CSS + shadcn/ui  │
│  REST：http://localhost:8080/api/v1                         │
│  IM  ：ws://localhost:8080/ws/im?token=...                  │
└──────────────────────┬──────────────────────────────────────┘
                       │
                       ▼
┌─────────────────────────────────────────────────────────────┐
│                   API Gateway (8080)                        │
│            路由、CORS、负载均衡（Nacos）                      │
└──────────────────────┬──────────────────────────────────────┘
                       │
     ┌────────────┬────┴────┬────────────┬────────────┐
     ▼            ▼         ▼            ▼            ▼
┌─────────┐ ┌──────────┐ ┌────────┐ ┌─────────┐ ┌──────────┐
│user-svc │ │game-core │ │ ai-svc │ │chat-svc │ │admin-svc │
│  8081   │ │   8082   │ │  8083  │ │  8084   │ │  8085    │
│资料/好友│ │记录/统计 │ │对话/摘要│ │消息/IM  │ │后台聚合  │
│         │ │排行榜    │ │        │ │         │ │          │
└─────────┘ └──────────┘ └────────┘ └─────────┘ └──────────┘
     │            │          │           │            │
     └────────────┴──────────┴───────────┴────────────┘
                       │
                       ▼
┌─────────────────────────────────────────────────────────────┐
│ 当前服务实际依赖：Nacos(8848) · MySQL(3306) · Redis(6379)    │
│ 已移除：Zipkin · RocketMQ（P4 清理，代码与 Compose 均不再包含）│
└─────────────────────────────────────────────────────────────┘
```

各业务服务的外部路径形如 `http://localhost:{port}/{context-path}/api/v1/...`。日常联调走网关即可，不必直连服务端口。

| 服务 | 端口 | context-path | 健康检查 |
|------|------|----------------|----------|
| api-gateway | 8080 | 无 | `http://localhost:8080/actuator/health` |
| user-svc | 8081 | `/user-svc` | `http://localhost:8081/user-svc/actuator/health` |
| game-core-svc | 8082 | `/game-core-svc` | `http://localhost:8082/game-core-svc/actuator/health` |
| ai-svc | 8083 | `/ai-svc` | `http://localhost:8083/ai-svc/actuator/health` |
| chat-svc | 8084 | `/chat-svc` | `http://localhost:8084/chat-svc/actuator/health` |
| admin-svc | 8085 | `/admin-svc` | `http://localhost:8085/admin-svc/actuator/health` |
| lab-svc（实验能力，默认不启动） | 8086 | `/lab-svc` | `http://localhost:8086/lab-svc/actuator/health` |
| dict-svc | 8087 | `/dict-svc` | `http://localhost:8087/dict-svc/actuator/health` |
| auth-svc | 8088 | `/auth-svc` | `http://localhost:8088/auth-svc/actuator/health` |
| civ-svc（独立子产品） | 8089 | `/civ-svc` | `http://localhost:8089/civ-svc/actuator/health` |

---

## 技术栈

版本以仓库声明为准：后端见 `typingGame/pom.xml`，前端见 `app-64/package.json`。

### 前端

| 层次 | 技术 | 版本 | 说明 |
|------|------|------|------|
| 框架 | React | 18.x | 函数组件 + Hooks |
| 语言 | TypeScript | 5.9.x | 严格类型检查 |
| 构建 | Vite | 5.1.x | 开发与生产构建 |
| 样式 | Tailwind CSS | 3.4.x | 原子化样式 |
| 组件 | shadcn/ui（Radix UI） | - | 基础交互组件 |
| 路由 | React Router | 7.9.x | 页面路由 |
| HTTP | axios | 1.x | REST，统一走 `src/db/client.ts` |
| 图表 | Recharts | 2.15.x | 趋势与统计 |
| 实时 | WebSocket | - | 好友私聊，路径 `/ws/im` |
| 测试 / 检查 | Vitest、Biome | 2.1.x / 2.3.x | `pnpm test`、`pnpm lint` |

### 后端

| 层次 | 技术 | 版本 | 说明 |
|------|------|------|------|
| 运行时 | JDK | 22 | `java.version` |
| 框架 | Spring Boot | 3.3.13 | 各服务独立进程 |
| 微服务 | Spring Cloud | 2023.0.4 | Gateway、负载均衡 |
| 注册发现 | Spring Cloud Alibaba / Nacos | 2023.0.1.0 / 镜像 v2.3.0 | 默认 profile 为 `local` |
| 数据访问 | Spring Data JPA、Druid | Druid 1.2.23 | MySQL 8.0 |
| 缓存 / 锁 | Redis、Redisson | Redis 7.2、Redisson 3.26.0 | 会话与热点数据；锁在游戏核心服务 |
| 认证 | JJWT | 0.12.5 | 无状态 JWT |
| 对象映射 | MapStruct | 1.5.5 | DTO / Entity |
| 数值 | Commons Math3 | 3.6.1 | 难度与统计计算 |

`typingGame/docker-compose.yml` 默认拉起 Nacos、Redis、MySQL 与 8 个服务（网关 + 7 个核心微服务）；实验能力 `lab-svc` 用 `--profile lab`、独立子产品 `civ-svc` 用 `--profile civ` 显式开启。Zipkin 与 RocketMQ 已在 P4 清理中移除，代码里也没有接入它们。

---

## 项目结构

```
superTyping/
├── app-64/                          # 前端（React + TypeScript）
│   ├── src/
│   │   ├── components/              # 可复用 UI（ui/ = shadcn，common/ = 壳层）
│   │   ├── features/                # 领域逻辑、hooks、特性内组件
│   │   ├── contexts/                # 登录态、游戏配置
│   │   ├── db/                      # axios 实例、拦截器、令牌刷新
│   │   ├── game/                    # 游戏循环、怪物、自适应
│   │   ├── pages/                   # 路由页面（只做编排）
│   │   ├── services/                # 按业务域拆分的 API 封装
│   │   ├── workbench/               # 应用 Manifest、注册表、路由装配、远程应用宿主
│   │   └── routes.tsx               # 路由表
│   ├── docs/                        # 前端 PRD、接口说明
│   └── package.json
│
├── typingGame/                      # 后端聚合工程
│   ├── pom.xml
│   ├── libs/kernel/                 # 共享内核库：DTO、枚举、工具、全局异常（不含 JPA 实体）
│   ├── libs/security/               # 认证授权库：JWT、认证过滤器、令牌吊销
│   ├── api-gateway/                 # 8080
│   ├── user-svc/                    # 8081 资料、配置、好友
│   ├── auth-svc/                    # 8088 登录凭证、JWT、工作台票据
│   ├── game-core-svc/               # 8082 对局、统计、自适应、排行榜
│   ├── ai-svc/                      # 8083 对话、会话历史与训练摘要
│   ├── chat-svc/                    # 8084 消息、通知、IM
│   ├── admin-svc/                   # 8085 管理聚合，转发内部接口
│   ├── lab-svc/                     # 8086 群体智能实验室
│   ├── dict-svc/                    # 8087 系统词库、自定义词库、词库文件
│   ├── deploy/                      # Dockerfile、smoke.ps1、手工迁移脚本
│   ├── DB/                          # 建库脚本与全库基线
│   └── docker-compose.yml
│
├── docs/                            # 架构、算法、联调与流程
│   （项目公共约束.md 已归档 docs/archive/，内容并入 .trae/rules/project-rules.md）
└── README.md
```

---

## 快速启动

### 环境要求

| 项目 | 要求 |
|------|------|
| 前端 | Node.js ≥ 18，pnpm ≥ 8 |
| 后端 | JDK 22，Maven 3.6+ |
| 基础设施 | Docker 与 Docker Compose。需要 MySQL 8、Redis 6+、Nacos 2.3 |

### 1. 启动基础设施

在 `typingGame` 目录执行：

```bash
cd typingGame
docker compose up -d
```

默认栈不含实验服务 `lab-svc` 与独立子产品 `civ-svc`。需要实验能力时执行 `docker compose --profile lab up -d lab-svc`，并在前端设置 `VITE_ENABLE_EXPERIMENTS=true`（见 [实验室与生产隔离声明](docs/architecture/lab-production-isolation.md)）。

Compose 会创建网络和数据卷，并映射这些端口：

| 组件 | 地址 | 本地默认凭据 |
|------|------|----------------|
| MySQL 8.0 | `127.0.0.1:3306` | root / `123456`。库按服务分为 `typing_game_user`、`typing_game_auth` 等 9 个（含 `typing_game_lab`、`typing_game_civ`） |
| Redis 7.2 | `127.0.0.1:6379` | 密码 `123456` |
| Nacos 2.3.0 | `http://127.0.0.1:8848/nacos` | 控制台 `nacos` / `nacos`。Compose 未开启鉴权（NACOS_AUTH_ENABLE=false） |

首次创建 MySQL 数据卷时，入口脚本 `DB/00-create-schemas.sql` 只建 9 个空 schema；表结构与种子数据由各服务启动时的 Flyway 脚本 `src/main/resources/db/migration/V1__init.sql` 建立（`ddl-auto=validate`）。`DB/typing_word_game.sql` 是全库单文件基线，仅供人工查阅或应急建库，服务不会执行它。

服务配置默认连接 `root` / `123456`，与 Compose 的 root 密码一致。改密码时同时改 `MYSQL_PASSWORD`，或改各服务 `application-local.yml`。

### 2. 启动后端

默认 profile 是 `local`，会读取各模块的 `application-local.yml`。Nacos 就绪后再启动服务。

```bash
cd typingGame
mvn clean package -DskipTests

java -jar user-svc/target/user-svc-0.0.1-SNAPSHOT.jar
java -jar auth-svc/target/auth-svc-0.0.1-SNAPSHOT.jar
java -jar game-core-svc/target/game-core-svc-0.0.1-SNAPSHOT.jar
java -jar ai-svc/target/ai-svc-0.0.1-SNAPSHOT.jar
java -jar chat-svc/target/chat-svc-0.0.1-SNAPSHOT.jar
java -jar admin-svc/target/admin-svc-0.0.1-SNAPSHOT.jar
java -jar lab-svc/target/lab-svc-0.0.1-SNAPSHOT.jar
java -jar dict-svc/target/dict-svc-0.0.1-SNAPSHOT.jar
java -jar api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar
```

领域服务可以并行启动。网关依赖 Nacos 里的服务名做负载均衡，放在最后更不容易在第一次请求时找不到实例。开发时也可以按模块启动，例如：

```bash
mvn -pl user-svc -am spring-boot:run
```

首次启动后还要搬一次凭证：认证已由 `auth-svc` 接管（凭证表 `auth_credential`），种子用户只写在 `user_info`，不搬就无法登录。新库同样要执行（脚本幂等，可重复跑）：

```bash
docker exec -i mysql mysql -uroot -p123456 < deploy/migrations/001-auth-credential-up.sql
```

镜像构建用 `typingGame/deploy/docker/Dockerfile`（`--build-arg SERVICE=<模块名>`，需先 `mvn -pl <模块> -am package`）；`typingGame/docker-compose.yml` 已把 8 个服务和 Nacos/Redis/MySQL 编在一起，起栈后跑 `typingGame/deploy/smoke.ps1` 可做冒烟。表结构由各服务启动时的 Flyway 脚本建立，不再需要手工导入 SQL。staging/prod 的镜像由 `.github/workflows/release.yml` 构建并推送 GHCR，部署与回滚见 [多环境部署与发布手册](docs/guides/deploy-and-release.md)。

### 3. 启动前端

```bash
cd app-64
pnpm install
pnpm dev
```

浏览器打开 `http://localhost:5173`。前端 axios 的 baseURL 是 `http://localhost:8080/api/v1`，网关 CORS 默认放行这个源。

### 4. 确认联通

1. Nacos 控制台能看到 `user-svc`、`auth-svc`、`game-core-svc`、`ai-svc`、`chat-svc`、`admin-svc`、`dict-svc`、`api-gateway`（启用 `--profile lab` 后另有 `lab-svc`）。
2. `curl http://localhost:8080/actuator/health` 返回 UP。
3. 用下面的种子账号登录。管理后台是 `/apps/admin`，需要管理角色。

---

## 配置与环境变量

未设置变量时使用 `application-local.yml` 与前端代码里的默认值，可直接连本机 Compose。

### 后端（`local` profile）

| 变量 | 默认值 | 作用 |
|------|--------|------|
| `NACOS_SERVER_ADDR` | `127.0.0.1:8848` | 注册中心 |
| `MYSQL_URL` | `jdbc:mysql://127.0.0.1:3306/typing_game_<domain>?...` | 数据源，每个服务连自己的库 |
| `MYSQL_USER` / `MYSQL_PASSWORD` | `root` / `123456` | 数据源账号 |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | `127.0.0.1` / `6379` / `123456` | 缓存 |
| `JWT_SECRET` | 各服务 local 配置中的开发密钥 | 签发与校验令牌。多服务必须使用同一密钥 |
| `AUTH_MFA_ENCRYPTION_KEY` | 空（由 `JWT_SECRET` 派生） | TOTP 密钥落库加密（Base64 的 16/24/32 字节）；生产必须显式注入，轮换会让已绑定用户需用恢复码重绑 |
| `AUTH_MFA_REQUIRED_ROLES` | 空（全员可选） | 强制启用双因素认证的角色，逗号分隔，如 `admin,platform_admin` |
| `CORS_ALLOWED_ORIGIN` | `http://localhost:5173` | 网关跨域来源 |
| `AI_LLM_URL` | `https://api.coze.cn/v1/workflow/run` | AI 对话的工作流地址 |
| `AI_LLM_API_KEY` | 空 | 为空时 AI 对话返回基于训练摘要的本地建议，其余功能不受影响 |
| `AI_LLM_WORKFLOW_ID` | local 配置中的开发工作流 ID | Coze workflow |
| `AI_OPENAI_INPUT_PRICE_PER_MILLION` / `AI_OPENAI_OUTPUT_PRICE_PER_MILLION` | `0` | OpenAI 兼容供应商单价（元/百万 token），用于后台 AI 用量预估；0 表示未定价 |
| `AI_COZE_INPUT_PRICE_PER_MILLION` / `AI_COZE_OUTPUT_PRICE_PER_MILLION` | `0` | Coze 单价（元/百万 token）；Coze 工作流不返回 usage 时费用显示为「用量未知」 |

`dev` profile 不提供这些默认值，部署时必须自行注入。敏感项不要写入仓库。

Compose 里的 Nacos 未开启鉴权（NACOS_AUTH_ENABLE=false），服务配置只写了地址、没有用户名和密码。如果注册失败并返回 403，可以在本地把 `NACOS_AUTH_ENABLE` 设为 `false` 后重建 Nacos 容器，或在 discovery 配置中补上控制台账号 `nacos` / `nacos`。

### 前端

复制 `app-64/.env.example` 为 `app-64/.env`。

| 变量 | 默认值 | 作用 |
|------|--------|------|
| `VITE_BACKEND_BASE_URL` | `http://localhost:8080` | 网关根地址，代码会再拼接 `/api/v1` |
| `VITE_IM_WS_URL` | 由网关地址推导为 `ws://localhost:8080/ws/im` | 私聊 WebSocket。令牌走查询参数 `token` |

---

## 服务与接口

对外统一入口：`http://localhost:8080`。下面的路径都已经包含在网关断言中。

| 路径前缀 | 目标服务 | 说明 |
|----------|----------|------|
| `/api/v1/auth/**` | auth-svc | 注册、登录、刷新、登出，以及工作台票据 `/auth/tickets`、`/auth/tickets/exchange` |
| `/api/v1/workbench/**` | auth-svc | 工作台远程应用清单（按登录用户与角色过滤） |
| `/api/v1/user/**` | user-svc | 用户设置 |
| `/api/v1/profiles/**` | user-svc | 资料、头像、个人统计 |
| `/api/v1/friends/**` | user-svc | 好友关系 |
| `/uploads/**` | user-svc | 头像等上传文件 |
| `/api/v1/game/**`、`/api/v1/model/**` | game-core-svc | 对局、记录、模型参数 |
| `/api/v1/stats/**` | game-core-svc | 字符统计、趋势、训练建议 |
| `/api/v1/ai/**` | ai-svc | AI 对话、会话列表与历史消息分页、训练摘要 |
| `/api/v1/messages/**` | chat-svc | 消息中心 |
| `/api/v1/leaderboard/**` | game-core-svc | 排行榜。公开读不包含 `/my-rank` |
| `/api/v1/dictionary/**`、`/api/v1/dictionaries/**` | dict-svc | 词库。`/dictionary` 是兼容别名 |
| `/ws/**` | chat-svc | 即时通信 WebSocket，只使用 `/ws/im?token=` |
| `/api/v1/admin/**` | admin-svc | 管理后台。由 admin-svc 转发到各服务 `/api/v1/internal/admin/**` |

响应体使用 `ResultMessage`：`code`、`msg`、`data`。未登录返回 401，无权限返回 403。

### 前端页面

页面挂在工作台应用下，实际路径由 `src/workbench/apps/<id>.tsx` 的 `basePath` 决定；旧的 `/prepare`、`/game` 等路径由 `LegacyRedirect` 重定向到新地址。

| 路径 | 页面 | 登录 |
|------|------|------|
| `/` | 启动台（应用磁贴 + 最近活动） | 否 |
| `/login`、`/register` | 登录、注册 | 否 |
| `/apps/typing/prepare`、`/apps/typing/game`、`/apps/typing/result` | 准备、对局、结算 | 是 |
| `/apps/typing/profile`、`/apps/typing/trends` | 资料、趋势 | 是 |
| `/apps/typing/leaderboard` | 排行榜 | 否 |
| `/apps/typing/dictionary` | 词库 | 是 |
| `/apps/ai` | AI 智能体对话（多会话、历史回看） | 是 |
| `/apps/ai/coach` | AI 训练顾问与摘要 | 是 |
| `/apps/lab` | 群体智能实验室（实验能力，默认不注册，需 `VITE_ENABLE_EXPERIMENTS=true`） | 是 |
| `/apps/social/messages`、`/apps/social/friends`、`/apps/social/chat/:friendId` | 消息、好友、私聊 | 是 |
| `/apps/typing/settings` | 设置 | 是 |
| `/apps/admin` | 管理后台 | 是，且角色为 admin |

游戏模式取值：`endless`（无尽适应）、`dictionary`（词源界定）、`limit`（限时冲刺）。

---

## 核心特性

### 自适应进化

- **遗传算法**：按上一轮存活时间、消灭耗时和错误次数挑选父本，切片重组后生成下一轮字符串。说明见 [docs/genetic-algorithm.md](docs/domain/genetic-algorithm.md)
- **定向变异**：把部分字符替换成该玩家的易错字符
- **难度模型**：难度系数跟踪准确率相对 85% 的偏差；轮次只在难度升高后增加怪物数量。说明见 [docs/math-model.md](docs/domain/math-model.md)

### 模式

| 模式 | 标识 | 说明 |
|------|------|------|
| 无尽适应 | `endless` | 核心模式。字符池和父本随表现变化，直到被怪物碰到 |
| 词源界定 | `dictionary` | 使用系统词库或上传的 txt / doc / docx |
| 限时冲刺 | `limit` | 在同一套生成规则上增加倒计时 |

### 操作

- 敲击目标字符攻击当前锁定的怪物
- `Tab` 取消锁定
- `Shift` 切换中英文；中文模式下空格或 `Ctrl` 发射
- `Caps Lock` 或 `Shift` + 字母切换大小写

| 怪物类型 | 效果 | 基础积分 |
|----------|------|----------|
| NORMAL | 匀速前进 | 1 |
| ATTACKER | 周期性召唤普通小怪 | 3 |
| EVASIVE | 有概率回避一次正确输入 | 2 |
| SMART | 周围普通小怪向其靠拢 | 3 |

### 统计、社交、AI 与后台

- 字符级速度、准确率、趋势和训练建议来自 `game-core-svc`
- 好友关系在 `user-svc`；消息和私聊在 `chat-svc`；排行榜读写在 `game-core-svc`；词库在 `dict-svc`
- 私聊只走 `ws://<网关>/ws/im?token=`。打开时发送、正在输入和回执都在这条连接上，关闭时发送回退 `POST /api/v1/messages`，历史每 3 秒轮询一次
- 消息类型：文本、内置表情、图片和普通文件。图片和文件先上传到 `POST /api/v1/messages/attachments`，正文只存附件 id，下载要带登录令牌。发送方可以在 2 分钟内撤回，双方会话行一起标记
- 好友申请可以带 200 字附言。拉黑后不能再发消息，只有拉黑方能解除。在线状态看 Redis `im:online:{userId}`
- 表结构由各服务的 Flyway 迁移（`typingGame/<svc>/src/main/resources/db/migration/V1__init.sql`）在启动时建立，库按域分成 `typing_game_user` 等 9 个（含 `typing_game_auth`、`typing_game_lab`、`typing_game_civ`）；`typingGame/DB/typing_word_game.sql` 是全库单文件基线，仅供查阅和应急建库
- AI 对话读取真实对局和字符统计，会话与历史消息存在 ai-svc（`/api/v1/ai/conversations`）。未配置 `AI_LLM_API_KEY` 或供应商全部失败时，返回「AI 服务暂时不可用」并附基于训练摘要的本地建议（确定性文案，不消耗 AI 配额）
- `/admin` 覆盖用户、记录、词库、排行榜、统计、模型参数和日志趋势。领域查询在各服务的内部管理接口中完成
- 后台角色：`user`、`admin`（超级管理员）、`platform_admin`、`content_admin`、`data_admin`、`support`（客服，用户资料只读）、`content_reviewer`（内容审核，内容资源只读）；授权按权限点（资源读写）判定，角色分配与开放 API Key 签发/吊销仅 `admin`

---

## 本地账号

`user_info` 的 Flyway 初始化脚本写入了两个开发账号，只用于本机。密码校验发生在 `auth-svc`，所以要先执行上一节的一次性凭证迁移，否则登录会提示用户不存在或密码错误。任何共享或公网环境都要先改掉密码和 `JWT_SECRET`。

> 首次登录强制改密：仍使用种子默认口令的账号登录后只能访问设置页与改密接口（其他业务请求返回 403），改密成功后需用新密码重新登录。

| 用户名 | 密码 | 角色 |
|--------|------|------|
| `admin` | `admin123` | admin，可进 `/admin` |
| `test` | `test123` | user |

---

## 开发与校验

约束全文在 [.trae/rules/project-rules.md](.trae/rules/project-rules.md)（已整合原「项目公共约束」与「AI 通用公共组件编码约束规范」）。和本次仓库直接相关的检查命令：

```bash
# 前端
cd app-64
pnpm lint
pnpm test
pnpm build

# 后端
cd typingGame
mvn compile
mvn -o test          # 含各服务 ArchitectureTest 分层护栏
```

接口、网关路由或表结构有变更时，同步改本 README 或对应模块文档，并给出迁移 SQL。管理能力先加在所属服务的 `/api/v1/internal/admin/**`，再由 `admin-svc` 转发。

---

## 文档索引

| 文档 | 内容 |
|------|------|
| [app-64/README.md](app-64/README.md) | 前端结构、脚本、路由、请求层 |
| [app-64/docs/prd.md](app-64/docs/prd.md) | 产品需求 |
| [app-64/docs/API.md](app-64/docs/API.md) | 前端侧接口说明 |
| [typingGame/README.md](typingGame/README.md) | 后端模块、玩法、运行与存量凭证迁移 |
| [typingGame/docs/backend-structure-spec.md](typingGame/docs/backend-structure-spec.md) | 后端目录、分层与配置的权威规范 |
| [docs/app-integration-guide.md](docs/frontend/app-integration-guide.md) | 新应用接入 SOP（含远程应用 iframe 桥协议） |
| [typingGame/DB/数据库设计说明文档.md](typingGame/DB/数据库设计说明文档.md) | 表结构 |
| [docs/backend-architecture.md](docs/archive/backend-architecture.md) | 后端架构 |
| [docs/frontend-backend-integration.md](docs/api/frontend-backend-integration.md) | 联调过程记录 |
| [docs/project-flow.md](docs/overview/project-flow.md) | 注册、对局、结算流程 |
| [docs/production-architecture.md](docs/architecture/production-architecture.md) | 分层、异常和设计模式落点 |
| [docs/genetic-algorithm.md](docs/domain/genetic-algorithm.md) | 遗传出题 |
| [docs/math-model.md](docs/domain/math-model.md) | 动态难度模型 |
| [.trae/rules/project-rules.md](.trae/rules/project-rules.md) | 开发、接口和安全约束（整合原两份规范） |

联调文档里若仍出现 `http://localhost:8080/typingWord`，以当前代码为准：网关没有 `typingWord` 前缀，前端 baseURL 是 `http://localhost:8080/api/v1`。

---

## 许可证

MIT License

Copyright © 2026 打字进化游戏
