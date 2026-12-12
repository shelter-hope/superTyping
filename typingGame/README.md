# 打字进化游戏 · 后端

<div align="center">
  <h1>⌨️ 打字进化游戏</h1>
  <p>基于 Spring Boot 3.3 的微服务架构后端，提供游戏核心逻辑、自适应算法、数据统计、社交系统与 AI 集成能力。</p>
</div>

前端代码位于同级目录 **`app-64`**，技术栈为 React + TypeScript + Vite。联调时需同时启动后端与前端，前端通过 API 网关访问后端接口。

---

## 目录

- [项目概述](#项目概述)
- [技术栈](#技术栈)
- [微服务架构](#微服务架构)
- [项目结构](#项目结构)
- [服务列表](#服务列表)
- [API 路由](#api-路由)
- [核心功能模块](#核心功能模块)
- [游戏玩法说明](#游戏玩法说明)
- [安装与运行](#安装与运行)
- [开发规范](#开发规范)
- [部署与运维](#部署与运维)
- [许可证](#许可证)

---

## 项目概述

打字进化游戏后端采用微服务架构，将原有单体应用拆分为多个独立服务，通过 API 网关统一对外提供服务。核心能力包括：

- **用户认证与授权**：JWT 令牌机制，支持注册、登录、权限管理
- **游戏核心逻辑**：字符怪物生成、自适应难度调节、积分计算
- **数据统计与分析**：打字行为记录、趋势分析、训练建议生成
- **社交系统**：好友管理、消息中心、好友私聊。REST 可独立使用；实时推送走网关 `/ws/im`，断线时前端回退轮询
- **词库管理**：系统词库、自定义词库上传与管理
- **AI 服务**：LLM 对话集成，提供智能训练指导
- **管理后台**：用户管理、游戏配置、数据监控。当前 `/admin/**` 由独立 `admin-svc` 聚合提供，并代理调用各领域服务的 `/internal/admin/**` 内部接口。

---

## 技术栈

### 核心技术

| 分类 | 技术 | 版本 | 说明 |
|------|------|------|------|
| 应用框架 | Spring Boot | 3.3.x | Java 后端主流框架 |
| 微服务治理 | Spring Cloud | 2023.0.x | 服务注册发现、配置管理 |
| 服务注册 | Nacos | 2.3.x | 服务发现与配置中心 |
| API 网关 | Spring Cloud Gateway | - | 统一入口、路由转发 |
| 数据访问 | Spring Data JPA | - | ORM 框架，简化数据操作 |
| 关系数据库 | MySQL | 8.0+ | 存储用户、游戏记录、词库等核心数据 |
| 连接池 | Druid | 1.2.x | 高性能数据库连接池 |
| 缓存 | Redis | 6.0+ | 会话管理、缓存热点数据 |
| 分布式锁 | Redisson | 3.26.x | Redis 分布式锁与缓存 |
| 认证 | JWT (JJWT) | 0.12.x | 无状态身份认证 |
| 实时通信 | WebSocket | - | 好友聊天、消息推送 |
| 对象映射 | MapStruct | 1.5.x | DTO/Entity 转换 |
| 工具库 | Lombok | - | 简化 Java 代码 |
| 数学计算 | Apache Commons Math3 | 3.6.x | 难度系数计算、统计分析 |
| Excel 处理 | EasyPOI | 4.4.x | 数据导出 |
| 文件解析 | Apache POI | 5.2.x | Word/PDF 文件解析 |

---

## 微服务架构

```
┌─────────────────────────────────────────────────────────────┐
│                       客户端 / 前端                          │
└───────────────────────────────┬─────────────────────────────┘
                                │ HTTP/WebSocket
                                ▼
┌─────────────────────────────────────────────────────────────┐
│                     API Gateway (8080)                      │
│                    统一入口、路由转发                         │
└───────────────────────────────┬─────────────────────────────┘
                                │
        ┌───────────────────────┼───────────────────────┐
        │                       │                       │
        ▼                       ▼                       ▼
┌───────────────┐     ┌─────────────────┐     ┌─────────────────┐
│   User Svc    │     │  Game-Core Svc  │     │     AI Svc      │
│   (8081)      │     │    (8082)       │     │    (8083)       │
│  ├─ 认证      │     │  ├─ 游戏核心    │     │  ├─ AI对话      │
│  ├─ 用户管理  │     │  ├─ 排行榜      │     │  ├─ 训练建议    │
│  └─ 好友管理  │     │  ├─ 自适应算法  │     │  └─ LLM集成     │
└───────────────┘     └─────────────────┘     └─────────────────┘
        │                       │                       │
        ▼                       ▼                       ▼
┌───────────────┐     ┌─────────────────┐     ┌─────────────────┐
│   Chat Svc    │     │   Admin Svc     │     │   Dict Svc      │
│   (8084)      │     │    (8085)       │     │    (8087)       │
│  ├─ 消息中心  │     │  ├─ 后台聚合    │     │  ├─ 词库管理    │
│  └─ IM /ws/im │     │  └─ 转发内部接口│     │  └─ 词库文件    │
└───────────────┘     └─────────────────┘     └─────────────────┘
                                │
                                ▼
┌─────────────────────────────────────────────────────────────┐
│  服务实际依赖：Nacos(8848) | Redis(6379) | MySQL(3306)       │
│  已移除：Zipkin | RocketMQ（P4 清理，Compose 与代码均不含） │
└─────────────────────────────────────────────────────────────┘
```

---

## 项目结构

```
typingGame/
├── pom.xml                          # 聚合父项目，管理依赖版本
├── libs/                            # 公共库（不启动、无业务入口）
│   ├── kernel/                      # typing-game-kernel：实体 / DTO / 枚举 / 工具 / VO / 全局异常
│   │   ├── src/main/java/com/typinggame/
│   │   │   ├── common/              # 跨服务契约与横切组件
│   │   │   │   ├── admin/           # 管理端过滤器与分页支持
│   │   │   │   ├── exception/       # 全局异常处理
│   │   │   │   └── im/              # IM 契约常量与在线状态键
│   │   │   ├── dto/                 # 共享DTO（按功能分组）
│   │   │   ├── entity/              # 共享实体（按功能分组）
│   │   │   ├── enums/               # 共享枚举
│   │   │   ├── util/                # 共享工具类
│   │   │   └── vo/                  # 共享视图对象
│   │   └── pom.xml
│   └── security/                    # typing-game-security：JWT 签发校验、认证过滤器、令牌吊销
│       ├── src/main/java/com/typinggame/common/security/
│       └── pom.xml
├── api-gateway/                     # API网关
│   ├── src/main/java/com/typinggame/gateway/
│   │   └── GatewayApplication.java
│   ├── src/main/resources/application.yml
│   └── pom.xml
├── user-svc/                        # 用户服务
│   ├── src/main/java/com/typinggame/user/
│   │   ├── controller/              # 认证、用户、好友控制器
│   │   ├── service/                 # 业务逻辑
│   │   ├── repository/              # 数据访问
│   │   └── config/                  # 安全配置
│   ├── src/main/resources/application.yml
│   └── pom.xml
├── game-core-svc/                   # 游戏核心服务
│   ├── src/main/java/com/typinggame/game/
│   │   ├── controller/              # 游戏、记录控制器
│   │   ├── service/                 # 业务逻辑
│   │   ├── repository/              # 数据访问
│   │   └── config/                  # 安全配置
│   ├── src/main/resources/application.yml
│   └── pom.xml
├── ai-svc/                          # AI服务
│   ├── src/main/java/com/typinggame/ai/
│   │   ├── controller/              # AI控制器
│   │   ├── service/                 # 业务逻辑
│   │   ├── repository/              # 数据访问
│   │   └── config/                  # 安全配置
│   ├── src/main/resources/application.yml
│   └── pom.xml
├── dict-svc/                        # 词库服务
│   ├── src/main/java/com/typinggame/dict/
│   │   ├── controller/              # 词库与后台词库接口
│   │   ├── service/                 # 词库业务
│   │   ├── repository/              # 词库数据访问
│   │   └── config/                  # 安全配置
│   ├── src/main/resources/application.yml
│   └── pom.xml
├── chat-svc/                        # 社交聊天服务
│   ├── src/main/java/com/typinggame/chat/
│   │   ├── controller/              # 消息、通知、IM 控制器
│   │   ├── service/                 # 业务逻辑
│   │   ├── repository/              # 数据访问
│   │   └── config/                  # 安全配置
│   ├── src/main/resources/application.yml
│   └── pom.xml
├── admin-svc/                       # 管理后台聚合服务
│   ├── src/main/java/com/typinggame/admin/
│   │   ├── controller/              # 管理后台聚合接口
│   │   └── config/                  # 安全配置
│   ├── src/main/resources/application.yml
│   └── pom.xml
├── DB/                              # 数据库脚本
│   ├── typing_word_game.sql
│   └── 数据库设计说明文档.md
├── docker-compose.yml               # 基础设施 + 服务编排
├── deploy/docker/Dockerfile         # 通用服务镜像（--build-arg SERVICE=<svc>）
├── docs/backend-structure-spec.md   # 目录/分层/配置权威规范
└── README.md
```

---

## 服务列表

| 服务名称 | 端口 | 职责 | 状态 |
|----------|------|------|------|
| api-gateway | 8080 | 统一入口、路由转发 | ✅ |
| auth-svc | 8088 | 认证中心：注册、登录、令牌签发/刷新、IM 票据与应用票据、开放读 API Key（Phase 2.2 起承接 `/api/v1/auth/**`） | ✅ |
| user-svc | 8081 | 用户管理、用户配置、好友管理、头像上传（认证能力已迁 auth-svc，旧端点 compat 期保留） | ✅ |
| game-core-svc | 8082 | 游戏核心逻辑、游戏记录、统计分析、自适应算法、排行榜 | ✅ |
| ai-svc | 8083 | AI 对话、训练建议、LLM 集成 | ✅ |
| chat-svc | 8084 | 消息中心、通知、IM | ✅ |
| admin-svc | 8085 | 管理后台聚合接口，代理调用各领域服务内部管理接口 | ✅ |
| lab-svc | 8086 | 群体智能实验室：算法定义、参数 schema 与预设（实验能力，默认不启动） | ✅（`--profile lab`） |
| dict-svc | 8087 | 系统词库、自定义词库、词条与词库文件 | ✅ |
| civ-svc | 8089 | 文明树：时代、技术领域与技术节点的公开只读时间轴（独立子产品） | ✅（`--profile civ`） |

---

## API 路由

API 网关统一入口：`http://localhost:8080`。对外路径没有 `/typingWord` 前缀，前端 baseURL 为 `http://localhost:8080/api/v1`。

| 路径前缀 | 目标服务 | 说明 |
|----------|----------|------|
| `/api/v1/auth/**` | auth-svc | 认证中心：注册、登录、`me`、令牌刷新、登出、改密；票据：`POST /api/v1/auth/tickets/ws`（IM 握手票据）、`POST /api/v1/auth/tickets`（应用票据）、`POST /api/v1/auth/tickets/exchange`（应用票据换受限 access token，免登公开端点）。token 语义与旧 user-svc 端点完全一致 |
| `/api/v1/workbench/**` | admin-svc | 工作台远程应用目录：`GET /api/v1/workbench/apps` 返回登录用户可见的远程应用清单（`workbench.remote-apps` 静态配置 + 角色过滤；条目 `required-roles` 空=登录即可见；未登录统一 401；非法条目跳过降级、其余照常返回） |
| `/api/v1/user/**` | user-svc | 用户设置等兼容路径 |
| `/api/v1/profiles/**` | user-svc | 用户资料、头像、用户统计 |
| `/api/v1/friends/**` | user-svc | 好友管理 |
| `/api/v1/game/**` | game-core-svc | 游戏核心逻辑、记录 |
| `/api/v1/stats/**` | game-core-svc | 字符统计、趋势分析、训练建议 |
| `/api/v1/export/**` | game-core-svc | 个人数据导出：`GET /api/v1/export/my-data?format=json\|csv`，导出主体只取登录态；JSON `schemaVersion=1`，CSV 带 UTF-8 BOM 与固定表头，对局上限 5000 |
| `/api/v1/admin/**` | admin-svc | 管理后台聚合接口，转发到各服务 `/api/v1/internal/admin/**` |
| `/api/v1/ai/**` | ai-svc | AI 助手对话 |
| `/api/v1/messages/**` | chat-svc | 消息中心：单聊/群聊消息、会话历史（`conversation/{id}`、`/before`、`/around` 定位）、转发、搜索、免打扰、整会话已读、附件（图片/文件/语音/表情包）。`POST /messages/ws-ticket` 已废弃（Phase 2.3 标 `@Deprecated`），票据改由 auth-svc `POST /api/v1/auth/tickets/ws` 签发，消费侧契约不变 |
| `/api/v1/groups/**` | chat-svc | 群聊：建群、邀请/移除成员、退群/解散、群公告、群主禁言、成员列表 |
| `/api/v1/stickers/**` | chat-svc | 自定义表情包：收藏、删除、按目标顺序重排 |
| `/api/v1/leaderboard/**` | game-core-svc | 排行榜。公开读不包含 `/my-rank` |
| `/api/v1/dictionary/**` | dict-svc | 词库管理兼容路径 |
| `/api/v1/dictionaries/**` | dict-svc | 词库管理 |
| `/api/v1/model/**` | game-core-svc | 模型参数 |
| `/api/v1/lab/**` | lab-svc | 群体智能算法与预设。算法 id：`boids`、`pso`、`ant-colony`、`genetic`。公开读：`GET /algorithms`、`GET /presets`。登录后可增删改自己的预设。后台 `/api/v1/admin/lab/**` 由 admin-svc 转发到 `/internal/admin/lab/**` |
| `/api/v1/civ/**` | civ-svc | 文明树公开只读数据：`GET /api/v1/civ/tree` 一次返回时代、领域与技术节点（含原理、必然性、影响与学习资料） |
| `/api/v1/open/leaderboard/**` | game-core-svc | 开放读：排行榜。必须携带 `X-API-Key`（scope `leaderboard:read`），网关 `OpenApiKeyFilter` 校验后转发并剥离密钥头；limit 收敛 1–100 |
| `/api/v1/open/dictionaries/**` | dict-svc | 开放读：系统词库目录。必须携带 `X-API-Key`（scope `dictionary:read`）；仅系统词库元数据 |
| `/uploads/**` | user-svc | 头像等上传文件 |
| `/ws/**` | chat-svc | 即时通信 WebSocket，只使用 `/ws/im?token=`。票据接口仍保留，页面不再连接 `/ws` |

> **账号注销内部链路**：`DELETE /api/v1/auth/account`（auth-svc，重验密码 + 用户名确认）依次调用 `DELETE /api/v1/internal/accounts/{userId}`（game-core / chat / ai / dict / admin）与 `DELETE /api/v1/internal/users/{userId}`（user-svc），全部成功后才删除凭证。内部接口幂等，仅集群内可达；网关对含 `/internal/` 的路径一律 404。

## 核心功能模块

### 游戏核心模块

- **玩家系统**：玩家操作、状态管理、生命值系统
- **字符怪物系统**：怪物生成、移动、攻击、类型系统
- **游戏模式**：无尽适应模式、词源界定模式、限时冲刺模式
- **自适应机制**：实时调节下落速度、字符串难度、三维自适应
- **积分系统**：积分计算、排行榜

### 自适应进化算法

- **父本选择**：根据玩家表现选择优秀的字符字符串作为父本
- **切片重组**：将多个父本字符串切片后重新组合
- **定向变异**：针对玩家薄弱字符进行强化训练
- **难度系数 Dₜ**：默认只跟踪准确率相对 85% 的偏差，单轮最多变化 0.05。生效参数来自 `game_rule_config`（`DB/typing_word_game.sql` 中的种子行），由 `RuleConfigService` 缓存；缺失时回退代码默认值。模型说明见仓库 `docs/math-model.md`。
- **内部管理**：`GET/PUT /api/v1/internal/admin/game-rules/{key}`、`POST /{key}/publish`、`GET /{key}/versions`、`POST /game-rules/simulate`。`key` 为 `difficulty` 或 `genetic`。结算写入 `difficulty_before/after`，下一轮读取上一轮 `actual_accuracy`。

### 数据统计与分析模块

- **打字行为记录**：速度、准确率、易错单词/字母等
- **分析报告生成**：薄弱点标注、针对性训练建议
- **历史趋势图**：打字速度、准确率变化趋势

### 词库系统

- **自定义词库上传**：只接受 1MB 以内的 txt/csv，文件保存到 `typing.storage.dir`，通过网关 `/api/v1/dictionaries/files/{name}` 访问。
- **系统词库**：后台可新建、编辑、启停、删除、导入导出和词条分页维护。种子数据见 `DB/typing_word_game.sql`。
- **取词**：词源模式只使用启用中的系统词库，并按难度加权随机抽取。
- **单词熟练度**：记录单词练习情况，调整熟练度。

### 社交系统

- **好友管理**：申请可带附言，同意和拒绝只能由被申请人操作。拉黑把关系标为 `2` 并记下 `blocked_by`，只有拉黑方能解除。删除会去掉这一条关系。好友列表的在线状态读取 `im:online:{userId}`。
- **好友聊天**：REST 负责历史、断线补发和回退发送。发送使用 JSON body，带 `clientMsgId` 幂等和服务端序号。实时只有 `/ws/im?token=`：文本、表情、图片、文件、语音条、正在输入、已读、撤回和在线都走这条连接。下行先发到 Redis `im.events`，再由各实例交给本机连接。连接断开时前端回退轮询。图片限 5MB（jpeg、png、gif、webp），普通文件限 10MB（pdf、txt、zip），语音条限 2MB/60 秒（mp3、wav、m4a、aac、ogg、webm，`kind=7`），文件放在 `data/chat-files`，不进入公开上传目录。
- **引用回复**：发送携带 `quoteMessageId`，服务端落 `quote_preview` 快照（前 200 字），被引用消息撤回后引用条仍显示快照。
- **消息转发**：`POST /messages/forward`，`targetUserId`（好友）与 `targetGroupId`（群聊）二选一。
- **搜索与定位**：`GET /messages/search?keyword=` 全局搜本人会话消息（按时间倒序）；`GET /messages/conversation/{id}/around?messageId=` 以锚点为中心返回前后上下文窗口（时间正序），前端用于搜索结果跳转定位高亮。
- **免打扰**：`PATCH /messages/conversation/{id}/mute`，仅抑制前端未读红点与提示音，服务端未读计数不受影响。
- **群聊**：建群（可勾选好友）、邀请/移除成员、退群/解散（仅群主）、群公告（群主可改）、群主禁言成员、@提及（`mentionUserIds` 逗号串存库，`@全体成员` 仅群主生效）。群消息按成员各存一行（`receiver_id=0` 哨兵 + `group_id`），群会话行 `target_user_id=-groupId`；群变更（公告/成员/禁言）通过 WS 下行 `GROUP` 帧 `{type:'GROUP',groupId,time}` 通知在线成员拉取刷新。
- **自定义表情包**：`/stickers` CRUD + `PUT /stickers/order` 排序；收藏的是本人上传的 `kind=8` 附件（png/gif/webp ≤1MB）。
- **消息中心**：系统消息、好友消息和带附言的好友申请；会话行带 `conversationType`（1 单聊 / 2 群聊）、`hasMention`、`isMute`。
- 每服务 schema 由 Flyway 迁移脚本创建（chat-svc：`V1__init`、`V2__unique_conversation_server_seq`、`V3__group_voice_quote_sticker`），`DB/typing_word_game.sql` 仅作基线参考。

### AI 服务模块

- **AI 助手对话**：智能训练指导、问题解答
- **训练建议生成**：基于打字数据生成个性化建议

### 系统管理模块

- **用户管理**：用户信息、权限管理
- **游戏记录管理**：查看、删除游戏记录
- **怪物管理**：怪物属性、行为参数配置
- **字符规则配置**：可视化配置字符生成和行进规则
- **难度调节**：调整游戏难度系数和权重

---

## 游戏玩法说明

### 基本操作

- **键盘输入**：敲击对应字符攻击字符怪物
- **Tab 键**：取消当前锁定的字符怪物
- **Shift 键**：切换中英文输入法
- **Caps Lock**：切换大小写
- **Shift + 字母**：临时切换大小写

### 字符怪物类型

| 类型 | 特殊效果 | 积分 |
|------|----------|------|
| NORMAL | 普通型，无特殊效果，匀速前进 | 1 |
| ATTACKER | 攻击型，生成后每 5 秒新增 1 个普通小怪 | 3 |
| EVASIVE | 回避型，30% 概率规避玩家单次输入的正确字符 | 2 |
| SMART | 智慧型，下落过程中周围小怪会向其聚拢 | 3 |

### 游戏模式

#### 无尽适应模式（核心）

1. 玩家勾选设置构成字符串的字符类型
2. 系统根据选定字符类型生成第一轮字符怪物
3. 玩家开始攻击，系统记录打字数据
4. 下一轮系统挑选上一轮表现好的字符怪物作为父本，进行字符切片重组和定向变异
5. 重复以上过程，直到玩家失败

#### 词源界定模式

1. 玩家上传自定义词库文件或选择系统词库
2. 系统随机抽取选定词库中的字符串生成字符怪物
3. 玩家开始攻击，系统记录打字数据
4. 下一轮系统结合上一轮表现好的字符怪物和词库数据生成新的字符怪物
5. 重复以上过程，直到玩家失败

#### 限时冲刺（趣味模式）

在相同 Dₜ 与怪物生成规则下，增加限时等规则变体，具体玩法见前端与配置。

---

## 安装与运行

### 环境要求

- **JDK 22**：Java 开发环境
- **MySQL 8.0+**：关系型数据库
- **Redis 6.0+**：缓存数据库
- **Maven 3.6+**：项目构建工具
- **Docker & Docker Compose**：容器化部署（可选）

`application-local.yml` 内置了本地默认值（`MYSQL_PASSWORD` / `JWT_SECRET` / `REDIS_PASSWORD`）。使用 Compose 时再设置 `MYSQL_ROOT_PASSWORD`。双因素认证的 TOTP 密钥使用 `AUTH_MFA_ENCRYPTION_KEY` 加密（生产必须注入，未配置时由 `JWT_SECRET` 派生，仅限本地），`AUTH_MFA_REQUIRED_ROLES` 可强制指定角色启用。网关默认每个 IP 每秒 30 次、每个访问令牌每秒 20 次，`/internal/` 路径不会被转发。Prometheus 指标在各服务的 `/actuator/prometheus`；可选观测栈 `docker compose --profile observability up -d` 提供 Prometheus、Loki/Promtail 集中日志与 Grafana 看板（`http://localhost:3000`），加 `TRACING_ENABLED=true` 时同时开启 Zipkin 分布式追踪（`http://localhost:9411`），见 `docs/observability.md`。

这条基线没有带上 Testcontainers。本环境没有 Docker，规则、词库和即时通讯的集成测试留在各自阶段的单元测试里。

### 快速启动（推荐）

使用 Docker Compose 启动基础设施：

```bash
cd typingGame
docker-compose up -d
```

默认栈为网关 + 7 个核心微服务，不含实验能力 `lab-svc` 与独立子产品 `civ-svc`；需要时用 `docker compose --profile lab up -d lab-svc` / `--profile civ` 显式启动。

等待 Nacos、Redis、MySQL 等服务启动完成。

MySQL 首次初始化只建 9 个空 schema（`DB/00-create-schemas.sql`，含实验能力 `lab` 与独立子产品 `civ`）；表结构与种子数据由各服务启动时的 Flyway 脚本 `src/main/resources/db/migration/V1__init.sql` 建立，`ddl-auto` 固定为 `validate`。`DB/typing_word_game.sql` 保留为全库单文件基线（人工查阅 / 应急建库），服务不再执行它。

本地默认连接：MySQL `root` / `123456`，库按服务分为 `typing_game_user`、`typing_game_auth`、`typing_game_game`、`typing_game_ai`、`typing_game_chat`、`typing_game_admin`、`typing_game_lab`、`typing_game_dict`、`typing_game_civ`；Redis 密码 `123456`。种子账号见仓库根目录 README。Compose 未开启 Nacos 鉴权（本地/演示栈）；生产请打开并给每个服务补 `spring.cloud.nacos.discovery.username/password`。

服务镜像统一由 `deploy/docker/Dockerfile` 构建（`--build-arg SERVICE=<模块名>`，需先 `mvn -pl <模块> -am package`）；`docker-compose.yml` 默认包含网关与 7 个核心服务及健康检查，起栈后可直接跑 `pwsh ./deploy/smoke.ps1` 做冒烟（8 个健康检查 + 登录/核心接口 + 内部接口经网关必须 404 的断言）；启用 `--profile lab` 后加 `-IncludeLab` 一并检查实验服务。种子账号被标记「首次登录强制改密」时，脚本会先走真实改密链路再验证业务接口，可用 `-Username/-Password/-NewPassword` 覆盖默认口令。

### 存量凭证迁移（auth-svc 切换前必做）

认证已由 auth-svc 接管（`typing_game_auth.auth_credential`），存量用户密码仍需从 `typing_game_user.user_info` 搬一次，否则切换后老用户无法登录：

1. 启动 auth-svc（或其 Flyway `V1__init.sql`）确保 `auth_credential` 表已存在；
2. 执行 `deploy/migrations/001-auth-credential-up.sql`（按 `user_id` upsert，可重复执行；新装空库执行为空操作）；
3. 校验 `user_info` 有密码的行数与 `auth_credential` 行数一致（脚本头部给了两条 SQL）；
4. 再执行 `002-user-password-nullable-up.sql` 把 `user_info.password` 改为可空，最后才切流 `/api/v1/auth/**`。

回滚按 001/002 的 `-down.sql` 逆序执行（回退前先把 `auth_credential.password_hash` 回写 `user_info.password`，见 002-down 注释）。

auth-svc 启动时还会执行 `V3__force_password_change.sql`：新增 `must_change_password` 列，并把仍匹配种子默认哈希的账号标记为需改密。带标记的账号登录后只能访问改密/登出/me/刷新与 actuator，其他请求返回 403；改密成功后标记清零，需用新密码重新登录。

### 开放读 API Key（auth-svc）

`typing_game_auth.api_key` 由 auth-svc 独占写入（Flyway `V2__api_key.sql`，每日配额列 `V4__api_key_daily_quota.sql`），回滚脚本 `deploy/migrations/004-api-key-down.sql` 与 `006-api-key-daily-quota-down.sql`。密钥明文只在创建响应返回一次，库中仅存 SHA-256 哈希与前缀。

- 管理入口：`/api/v1/admin/api-keys`（admin-svc 代理到 auth-svc `/api/v1/internal/admin/api-keys`）。平台域可查看，**签发/吊销仅 `admin`**。
- 调用量：列表返回 `todayCalls` / `last7dCalls`，`GET /api/v1/admin/api-keys/{id}/usage?days=7` 返回按日明细。计数在 auth-svc 校验通过后写 Redis（按 Asia/Shanghai 自然日、保留 8 天），Redis 故障时降级为 0，不影响鉴权。
- 限流与配额：网关按密钥 SHA-256 摘要做固定窗口限流（`OPEN_API_PER_SECOND`，默认 20 次/秒），超限 429 且不调用 auth-svc；密钥 `dailyQuota`（0=不限）在 auth-svc 用 Redis Lua 原子判定，配额用尽同样返回 429。两者 Redis 故障时均放行并告警。
- 校验入口：`POST /api/v1/internal/api-keys/validate`，仅集群内可达（网关对含 `/internal/` 的路径一律 404）。
- 网关配置：`OPEN_API_AUTH_BASE_URL`（默认 `lb://auth-svc`）、`OPEN_API_VALIDATE_TIMEOUT_MS`（默认 800）、`OPEN_API_PER_SECOND`（默认 20）；auth-svc 不可用时开放读接口返回 503（fail-closed），不影响站内登录与对局。

### 构建与运行

1. **构建项目**

```bash
mvn clean package -DskipTests
```

2. **启动各服务**（按顺序启动）

```bash
# 启动 API 网关
java -jar api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar

# 启动用户服务
java -jar user-svc/target/user-svc-0.0.1-SNAPSHOT.jar

# 启动游戏核心服务
java -jar game-core-svc/target/game-core-svc-0.0.1-SNAPSHOT.jar

# 启动 AI 服务
java -jar ai-svc/target/ai-svc-0.0.1-SNAPSHOT.jar

# 启动聊天服务
java -jar chat-svc/target/chat-svc-0.0.1-SNAPSHOT.jar

# 启动词库服务
java -jar dict-svc/target/dict-svc-0.0.1-SNAPSHOT.jar

# 启动管理后台聚合服务
java -jar admin-svc/target/admin-svc-0.0.1-SNAPSHOT.jar
```

### 访问服务

- API 网关：`http://localhost:8080`
- 网关健康检查：`http://localhost:8080/actuator/health`
- 业务服务健康检查带 context-path，例如 `http://localhost:8081/user-svc/actuator/health`
- Nacos 控制台：`http://localhost:8848/nacos`（用户名/密码：nacos/nacos）

---

## 开发规范

### 代码规范

- 遵循 Java 编码规范（Google Java Style）
- 使用 Lombok 简化代码（@Data、@Slf4j 等）
- 采用 RESTful API 设计风格
- 分层架构：Controller → Service → Repository
- 统一响应封装：使用 `ResultMessage` 封装所有 API 响应
- 当前 `/admin/**` 已独立为 `admin-svc`，并通过内部 API 调用领域服务；各领域服务内部接口已按 Controller → InternalAdminService 分层，内部管理 Service 已去除直接 `EntityManager` 查询，改为 Repository-backed 实现。新功能开发时应优先在所属领域服务补 `/internal/admin/**` 能力，避免管理聚合层承载领域规则。

### 设计模式应用

项目实际应用的核心设计模式：

- **策略模式**：不同游戏难度调节策略
- **工厂模式**：创建不同类型的字符怪物
- **观察者模式**：游戏事件通知机制
- **模板方法模式**：定义游戏流程骨架
- **代理模式**：权限控制和日志记录

### 命名规范

- 包名：全小写，使用点分隔（`com.typinggame.controller.game`）
- 类名：首字母大写，驼峰命名（`GameController`）
- 方法名：首字母小写，驼峰命名（`getGameRecords`）
- 变量名：首字母小写，驼峰命名（`gameMode`）

---

## 部署与运维

### 部署方式

- **本地开发**：`docker compose up -d --build`，镜像标签默认 `typing-game/<svc>:local`
- **staging / prod**：镜像由 `.github/workflows/release.yml` 构建并推送 GHCR，部署时用 `--env-file deploy/env/*.env` 注入镜像前缀、版本与密钥；同一份 `docker-compose.yml` 通过 `IMAGE_PREFIX` / `IMAGE_TAG` / `IMAGE_PULL_POLICY` 切换环境
- 完整流程（发布、验收、回滚、已知限制）见 [多环境部署与发布手册](../docs/guides/deploy-and-release.md)

### 监控与日志

- 各服务暴露 `/actuator/health`、`/actuator/metrics`、`/actuator/prometheus` 与 `/actuator/loggers`
- 可选观测栈 `docker compose --profile observability up -d` 提供 Prometheus 告警、Loki/Promtail 集中日志与 Grafana 看板，见 [observability.md](docs/observability.md)
- 定期执行 [备份/容灾/回滚手册](../docs/guides/backup-and-recovery.md) 的备份与演练

### 配置管理

- 数据库、Redis、Nacos 地址与口令通过环境变量注入（见 `docker-compose.yml` 的 `x-service-env` 与 `deploy/env/*.env.example`）
- `JWT_SECRET`、AI 密钥等敏感信息只放环境变量，禁止入库；生产必须开启 Nacos 鉴权
- 规则参数在管理台按版本维护，支持灰度与回滚（见运营手册 §6.2）
- 数据保留期清理（game-core/chat/ai/admin）默认关闭且默认 dry-run，开启方式与验证步骤见运营手册 §6.7

---

## 许可证

MIT License

Copyright © 2026 打字进化游戏
