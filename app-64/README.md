# 打字进化游戏 · 前端

<div align="center">
  <h1>⌨️ 打字进化游戏</h1>
  <p>前端应用：提供游戏界面渲染、用户交互、数据可视化与实时通信能力。</p>
</div>

后端为 **Spring Boot 微服务架构** 工程，位于同级目录 **`typingGame`**，前端通过 API 网关（`VITE_BACKEND_BASE_URL`）与各微服务联调。

---

## 目录

- [项目概述](#项目概述)
- [技术栈](#技术栈)
- [项目结构](#项目结构)
- [架构说明](#架构说明)
- [环境变量](#环境变量)
- [安装与运行](#安装与运行)
- [脚本说明](#脚本说明)
- [路由与页面](#路由与页面)
- [API 服务层](#api-服务层)
- [游戏引擎](#游戏引擎)
- [开发规范](#开发规范)
- [许可证](#许可证)

---

## 项目概述

### 核心功能

- **自适应进化**：怪物与难度随表现变化，针对薄弱字符加强训练
- **数据驱动**：记录对局与字符级统计，支持趋势、对比与训练建议
- **游戏化**：无尽适应、词库、限时等模式，配合教程与实时反馈
- **社交**：消息中心、好友列表、单聊与群聊（建群/群管理/@提及/群主禁言）、语音条、引用回复、消息转发、全局搜索定位、会话免打扰、自定义表情包。实时通道为网关 `/ws/im`，断线后回退 REST 轮询
- **AI 智能体**：对话走后端 `/api/v1/ai/chat` 接口，训练摘要会读取真实对局与字符统计数据

### 管理后台（管理员）

- 数据概览、用户管理、游戏记录、怪物配置
- Dₜ 趋势、系统参数、系统词库、排行榜条目、字符统计总览
- 当前 `/apps/admin`（旧 `/admin` 别名）由后端独立 `admin-svc` 聚合提供，并通过各领域服务 `/internal/admin/**` 内部接口获取数据

### 架构适配

前端通过 **API 网关**（`http://localhost:8080`）统一访问后端微服务，前端请求层自动拼接 `/api/v1`：

| API 路径前缀 | 后端服务 | 职责 |
|-------------|----------|------|
| `/api/v1/auth/**` | auth-svc | 认证 |
| `/api/v1/user/**`、`/api/v1/profiles/**` | user-svc | 用户管理 |
| `/api/v1/friends/**` | user-svc | 好友管理 |
| `/api/v1/game/**` | game-core-svc | 游戏核心 |
| `/api/v1/stats/**` | game-core-svc | 统计分析 |
| `/api/v1/admin/**` | admin-svc | 管理后台聚合接口 |
| `/api/v1/ai/**` | ai-svc | AI 智能体对话与训练摘要 |
| `/api/v1/lab/**` | lab-svc | 群体智能实验室算法、预设与实验快照 |
| `/api/v1/civ/**` | civ-svc | 文明树时间轴（时代、领域、技术节点与学习资料，公开只读） |
| `/api/v1/workbench/**`、`/api/v1/auth/tickets/**` | auth-svc | 远程应用清单、一次性票据签发与代换 |
| `/api/v1/messages/**` | chat-svc | 消息中心（单聊/群聊、转发、搜索、免打扰、附件） |
| `/api/v1/groups/**` | chat-svc | 群聊管理 |
| `/api/v1/leaderboard/**` | game-core-svc | 排行榜 |
| `/api/v1/dictionary/**`、`/api/v1/dictionaries/**` | dict-svc | 词库管理 |

---

## 技术栈

| 分类 | 技术 | 版本 | 说明 |
|------|------|------|------|
| 前端框架 | React | 18.x | 函数组件 + Hooks |
| 语言 | TypeScript | 5.9.x | 严格类型检查 |
| 构建工具 | Vite | 5.1.x | 快速开发与构建 |
| 样式方案 | Tailwind CSS | 3.4.x | 原子化样式 |
| UI 组件库 | shadcn/ui | - | 基于 Radix UI 的企业级组件 |
| 路由 | React Router | 7.9.x | 前端路由管理 |
| HTTP 客户端 | axios | 1.x | REST API 请求 |
| 表单处理 | react-hook-form + zod | 7.x / 3.x | 表单验证与数据校验 |
| 图表 | Recharts | 2.15.x | 数据可视化 |
| 渲染引擎 | PixiJS | 8.22.x | 对局画布与群体智能实验室可视化 |
| 3D 时间轴 | Canvas 2D + 自研透视投影 | - | 文明树：轨道相机、拾取与深度排序，无额外 3D 依赖 |
| 实时通信 | WebSocket | - | 好友聊天、消息推送 |
| 字体 | Fontsource | 5.x | Inter / Noto Serif SC / JetBrains Mono 本地打包 |
| 测试 | Vitest | 2.1.x | 单元测试与集成测试 |
| 代码检查 | Biome + tsgo | 2.3.x | 代码规范与类型检查 |

---

## 项目结构

```
app-64/
├── src/
│   ├── components/              # 可复用 UI
│   │   ├── ui/                  # shadcn/Radix 基础组件（50 个）
│   │   ├── common/              # 壳层与通用组件（Header/AppNav/PageHeader 等）
│   │   ├── common/workbench-shell/  # 启动台、命令面板、通知铃
│   │   ├── game/ trends/ stats/ admin/ profile/ ai/ civ/  # 领域展示组件
│   ├── contexts/                # 跨应用状态（AuthContext、GameConfigContext）
│   ├── db/                      # apiClient、令牌刷新、会话事件；api.ts 已废弃
│   ├── features/                # 领域逻辑、hooks、特性内组件
│   │   ├── game/ im/ aichat/ lab/ civ/ admin/ social/ settings/
│   ├── game/                    # 非 React 对局引擎 / 仿真算法
│   ├── hooks/                   # 跨特性通用 Hooks（toast、移动端、IM）
│   ├── lib/                     # 工具库（头像等）
│   ├── pages/                   # 路由页面编排（含 pages/lab/）
│   ├── services/                # 唯一 HTTP / WS 业务层（业务从此导入）
│   │   ├── auth.ts / user.ts / game.ts / stats.ts / dictionary.ts
│   │   ├── friends.ts / im.ts / ai.ts / admin.ts / lab.ts / workbench.ts
│   │   └── imSocket.ts          # IM WebSocket 单例（非 HTTP）
│   ├── types/                   # 共享 TypeScript 类型（database/game/index）
│   ├── utils/                   # 工具函数（cn、趋势数据、错误处理）
│   ├── workbench/               # 多应用 Manifest、注册表、路由与远程应用
│   ├── routes.tsx               # 委托 buildWorkbenchRoutes()
│   ├── App.tsx                  # 应用根组件
│   ├── main.tsx                 # 应用入口
│   ├── index.css                # 全局样式与设计令牌
│   ├── global.d.ts / vite-env.d.ts / qrcode.d.ts  # 类型声明
├── public/                      # 静态资源
├── docs/                        # 文档（API、PRD、SQL）
├── .env.example                 # 环境变量示例
├── vite.config.ts               # Vite 配置
├── vitest.config.ts             # Vitest 配置
├── tailwind.config.js           # Tailwind CSS 配置
├── tsconfig.json                # TypeScript 配置
└── package.json                 # 依赖配置
```

---

## 架构说明

### 架构总览

`app-64` 是 **React 18 + TypeScript + Vite** 构建的单页应用（SPA），采用「壳层 + 工作台多应用 + 分层领域模块」的组织方式：

- **壳层**：负责路由挂载、登录鉴权、全局布局（Header / AppNav / Footer）、错误边界与跨应用状态。
- **工作台装配层**：`src/workbench/` 通过 Manifest 注册表装配 6 个应用，统一生成 `/apps/**` 路由、启动台磁贴、应用切换器与旧路径重定向。
- **页面层**：`src/pages/` 只做页面编排，不直接发起 HTTP 请求。
- **领域层**：`src/features/` 承载业务 hooks、纯函数与特性内组件；`src/game/` 承载与 React 无关的对局引擎与仿真算法。
- **通信层**：`src/services/` 是唯一业务 API 入口，统一经 `src/db/client.ts` 的 `apiClient` 访问 API 网关。
- **后端边界**：HTTP 统一走 `/api/v1/**`，IM 实时通道走网关 `/ws/im`，前端不直连任何微服务。

```mermaid
flowchart TB
  subgraph ENTRY["入口与壳层"]
    M[main.tsx] --> APP[App.tsx]
    APP --> SHELL[Header / AppNav / Footer]
    APP --> GUARD[ProtectedRoute]
    APP --> SAFE[AppErrorBoundary / PageMeta]
  end

  subgraph WORKBENCH["工作台装配层"]
    R[routes.tsx] --> B[buildRoutes.tsx]
    B --> REG[registry.ts]
    REG --> MAN[apps/*.tsx Manifest]
    REG --> REM[registry.remote.ts]
  end

  subgraph PAGES["页面层 pages"]
    P0[壳层页面]
    P1[键域页面]
    P2[IM / AI / Lab / Admin 页面]
  end

  subgraph DOMAIN["领域层"]
    F1[features/game]
    F2[features/im · aichat · lab · admin · social · settings]
    F3[game 对局引擎与仿真]
  end

  subgraph COMM["通信与全局状态"]
    S[services/*]
    C[db/client.ts apiClient]
    CTX[contexts: Auth / GameConfig]
  end

  APP --> R
  B --> P0
  B --> P1
  B --> P2
  P0 --> S
  P1 --> DOMAIN
  P2 --> DOMAIN
  DOMAIN --> S
  S --> C
  C --> GW["API 网关 :8080"]
  GW --> SVC[后端微服务]
  CTX --> APP
```

### 分层职责与依赖约束

| 层级 | 目录 | 职责 | 允许依赖 |
|------|------|------|----------|
| 入口与壳层 | `src/main.tsx`、`src/App.tsx`、`components/common/` | 应用挂载、Provider 组合、全局布局、鉴权守卫、错误边界 | 路由、上下文、页面 |
| 工作台装配层 | `src/workbench/` | 应用 Manifest、路由展开、权限过滤、远程应用、应用间事件 | `pages`、`services`、`contexts` |
| 页面层 | `src/pages/` | 页面结构与业务编排，组合特性组件与通用组件 | `features`、`components`、`services`、`game` |
| 领域层 | `src/features/`、`src/game/` | 领域 hooks、纯函数、算法、特性内组件、对局引擎 | 同层工具、`services`、`types`、`utils` |
| 通信层 | `src/services/`、`src/db/` | 按业务域封装接口；请求/响应拦截、令牌刷新、会话事件 | `db/client`、`types` |
| 基础能力 | `src/hooks/`、`src/utils/`、`src/lib/`、`src/types/` | 跨特性 hooks、工具函数、领域类型 | 无业务页面依赖 |

以下是[项目规则](../.trae/rules/project-rules.md) §3.3、§4.6 的前端要求；验收见 §1.2，存量例外按 §23 记录。

- 页面、通用组件、特性组件**禁止**直接使用 `axios` / `fetch`，业务请求必须经 `services/<domain>.ts`。
- `@/db/api` 已废弃，业务代码只能从 `@/services/*` 导入 API。
- 页面可直接调用领域 API，或通过 feature 调用；只有通信层接触 HTTP 客户端。壳层与工作台只做装配，不写领域规则。
- 跨应用能力通过 `workbench/bus.ts` 事件与 Manifest 生命周期扩展，不在页面间互相引用。

例：在 [lab manifest](src/workbench/apps/lab.tsx) 注册的[实验历史页](src/pages/lab/LabHistoryPage.tsx)调用 [fetchLabRuns](src/services/lab.ts)，由服务函数经 [apiClient](src/db/client.ts) 请求 `GET /api/v1/lab/runs`。新增工作台页面或业务 API 时沿用相应位置。

### 技术栈与核心依赖

**核心框架**

| 分类 | 技术 | 版本 | 说明 |
|------|------|------|------|
| UI 框架 | React / React DOM | 18.x | 函数组件 + Hooks，`StrictMode` |
| 语言 | TypeScript | 5.9.x | `tsc --noEmit` 严格类型检查 |
| 构建 | Vite | 5.1.x | 开发服务器、生产构建、`@` 路径别名 |
| 路由 | React Router / react-router-dom | 7.9.x | 声明式路由、懒加载、路由匹配 |
| 样式 | Tailwind CSS | 3.4.x | 原子化样式 + CSS 变量主题（明/暗） |
| 组件体系 | shadcn/ui + Radix UI | Radix 1.x / 2.x | 无样式可访问性原语 + 项目封装 |
| HTTP | axios | 1.13.x | 统一实例、拦截器、单飞刷新 |
| 状态 | React Context | - | `AuthContext`、`GameConfigContext` |
| 测试 | Vitest | 2.1.x | 与源码同目录的单元测试 |
| 质量 | Biome / tsgo（native-preview） | Biome 2.3.x / tsgo 7.0.0-dev | 代码检查与原生类型检查 |

**关键依赖（按用途）**

| 用途 | 依赖 | 使用位置 |
|------|------|----------|
| 对局与算法可视化 | `pixi.js` 8.22.x | `components/game/GameCanvas`、`pages/LabPage`、`features/lab/*` |
| 图表 | `recharts` 2.15.x | 趋势、统计、管理后台图表 |
| 表单与校验 | `react-hook-form` 7.66.x、`zod` 3.25.x、`@hookform/resolvers` 5.2.x | 表单类页面与对话框 |
| 图标 | `lucide-react` 0.553.x | 全局图标 |
| 命令面板 | `cmdk` 1.1.x | `workbench-shell/CommandPalette` |
| 抽屉 / 弹层 | `vaul` 1.1.x、Radix Dialog/Popover/Tooltip 等 | `components/ui/*` |
| 消息提示 | `sonner` 2.0.x、Radix Toast | 全局 Toaster 与轻提示 |
| 日期 | `date-fns` 3.6.x、`react-day-picker` 8.10.x | 日期格式化与日历 |
| 轮播 / 分栏 | `embla-carousel-react` 8.6.x、`react-resizable-panels` 2.1.x | 通用 UI 组件 |
| 二维码 / 视频 / OTP | `qrcode` 1.5.x、`video-react` 0.16.x、`input-otp` 1.4.x | 通用 UI 组件 |
| 文档头管理 | `react-helmet-async` 2.0.x | `PageMeta` 页面标题与描述 |
| 类名与变体 | `clsx` 2.1.x、`tailwind-merge` 3.3.x、`class-variance-authority` 0.7.x | `cn()` 与组件变体 |
| 字体 | `@fontsource/inter`、`@fontsource/noto-serif-sc`、`@fontsource/jetbrains-mono` | `main.tsx` 本地打包，离线可用 |

### 运行时装配与路由

**Provider 与壳层组合**

```text
main.tsx
└─ StrictMode
   └─ AppErrorBoundary
      └─ AppWrapper（HelmetProvider）
         └─ App
            └─ BrowserRouter
               └─ AuthProvider
                  └─ GameConfigProvider
                     ├─ SoundPreferenceSync（音效偏好同步）
                     ├─ AppShell（Header + AppNav + Routes + Footer）
                     └─ Toaster
```

`AppShell` 的职责：

1. 订阅远程应用清单版本，登录态变化时重新拉取；
2. 通过 `useAppLifecycle(findAppByPath(pathname))` 驱动当前应用的生命周期；
3. 按匹配到的路由声明判断 `immersive`，对局与聊天页隐藏 `AppNav` / `Footer`；
4. 用 `Suspense` 包裹懒加载页面，统一展示载入态。

**工作台路由装配**

```mermaid
flowchart LR
  A[workbench/apps/typing.tsx] --> R[registry.ts]
  B[workbench/apps/social.tsx] --> R
  C[workbench/apps/ai.tsx] --> R
  D[workbench/apps/lab.tsx] --> R
  E[workbench/apps/admin.tsx] --> R
  R -->|按 order 排序 / enabled 过滤| BR[buildRoutes.tsx]
  BR -->|basePath + routes| AR["/apps/** 正式路由"]
  BR -->|LegacyRedirect| LR["旧路径别名"]
  AR --> RT[routes.tsx]
  LR --> RT
  RT --> APP[App.tsx Routes]
```

Manifest 关键字段：

| 字段 | 作用 |
|------|------|
| `id` / `title` / `blurb` / `icon` | 应用身份与启动台展示 |
| `order` | 启动台排序 |
| `enabled(ctx)` | 按登录态 / 管理员身份过滤入口 |
| `basePath` / `homePath` | 应用路由前缀与首页 |
| `routes` | 应用内页面、鉴权、沉浸式、导航标记 |
| `category` | 启动台分组：`game / social / ai / lab / tool / biz` |
| `permissions` | 声明所需数据域（前端隐藏不等于授权） |
| `activityProvider` | 向启动台「最近活动」提供条目 |
| `lifecycle` | 进入 / 离开应用时的激活与清理 |
| `remote` | iframe 远程应用入口与 Origin 白名单 |

### 应用与页面模块

**六个工作台应用**

| 应用 | basePath | 首页 | 应用内路由 | 权限 |
|------|----------|------|-----------|------|
| 键域 | `/apps/typing` | `/apps/typing` | 概览、准备、对局、结算、档案、趋势、排行、词库、设置 | `profile`、`stats` |
| IM 即时通信 | `/apps/social` | `/apps/social/messages` | 消息、好友、私聊、群聊 | `profile`、`friends` |
| AI 智能体 | `/apps/ai` | `/apps/ai` | 对话、训练顾问 | `stats` |
| 群体智能实验室 | `/apps/lab` | `/apps/lab` | 实验台、历史、算法详情 | - |
| 文明树 | `/apps/civ` | `/apps/civ` | 3D 技术文明时间轴（沉浸式） | - |
| 管理后台 | `/apps/admin` | `/apps/admin` | 管理 | `admin` |

> 群体智能实验室是实验能力：生产构建默认不注册 `/apps/lab` 路由，也不显示启动台入口。本地演示需设置 `VITE_ENABLE_EXPERIMENTS=true` 并启动 `lab-svc`（`docker compose --profile lab up -d lab-svc`），详见 [实验室与生产隔离声明](../docs/architecture/lab-production-isolation.md)。

**页面清单与层级**

| 模块 | 路由 | 页面组件 | 职责 | 主要子模块 |
|------|------|----------|------|-----------|
| 壳层 | `/`、`/apps` | `LauncherPage` | 工作台启动台与最近活动 | `AppsDashboard`、`ParallaxScene` |
| 壳层 | `/login` | `LoginPage` | 登录 | `ui/button`、`ui/input` |
| 壳层 | `/register` | `RegisterPage` | 注册 | `ui/button`、`ui/input` |
| 壳层 | `*` | `NotFoundPage` | 404 | `ui/button` |
| 键域 | `/apps/typing` | `HomePage` | 键域概览与机制介绍 | `ParallaxScene` |
| 键域 | `/apps/typing/prepare` | `PreparePage` | 模式、词库、难度等开局配置 | `GameTutorial`、`gameRuntime` |
| 键域 | `/apps/typing/game` | `GamePage` | 对局运行（沉浸式） | `GameCanvas`、`GameUI`、`ErrorFeedback`、`GameResultView` |
| 键域 | `/apps/typing/result` | `ResultPage` | 结算与复盘入口 | `PageHeader`、结果操作 |
| 键域 | `/apps/typing/profile` | `ProfilePage` | 个人档案、训练摘要 | `UserAvatar`、`EditProfileDialog`、`getAiTrainingSummary` |
| 键域 | `/apps/typing/trends` | `TrendsPage` | 准确率、速度、错字对比趋势 | `AccuracyChart`、`SpeedChart`、`ErrorComparison` |
| 键域 | `/apps/typing/leaderboard` | `LeaderboardPage` | 排行榜 | `ui/tabs` |
| 键域 | `/apps/typing/dictionary` | `DictionaryPage` | 词库与词条管理 | `ui/input`、列表 |
| 键域 | `/apps/typing/settings` | `SettingsPage` | 账号、音效与偏好设置 | 表单与偏好开关 |
| IM | `/apps/social`、`/apps/social/messages` | `MessageCenterPage` | 会话列表、未读、建群、加好友 | `SearchDialog`、`CreateGroupDialog`、`AddFriendDialog` |
| IM | `/apps/social/friends` | `FriendsPage` | 好友列表与申请处理 | `AddFriendDialog`、`SquareAvatar` |
| IM | `/apps/social/chat/:friendId` | `ChatPage` | 单聊（沉浸式） | `useChatSession`、`StickerPanel`、`ForwardDialog` |
| IM | `/apps/social/chat/group/:groupId` | `ChatPage` | 群聊（沉浸式） | `GroupManageDialog`、`useVoiceRecorder` |
| AI | `/apps/ai` | `AiChatPage` | 多会话 AI 对话与历史回看 | `AiChatApp`、`SessionList`、`ChatPanel` |
| AI | `/apps/ai/coach` | `AIAssistantPage` | 单会话问答与清空重开 | `features/aichat/CoachChat` |
| 实验室 | `/apps/lab` | `LabPage` | 算法实验台与实时可视化 | `features/lab/registry`、`metricsBuffer`、PixiJS |
| 实验室 | `/apps/lab/:algorithmId` | `LabPage` | 指定算法的实验台 | 同上 |
| 实验室 | `/apps/lab/history` | `LabHistoryPage` | 实验快照历史 | `services/lab` |
| 管理 | `/apps/admin` | `AdminPage` | 管理后台聚合页 | `components/admin/*`（17 个） |

**旧路径兼容**：`/prepare`、`/game`、`/result`、`/profile`、`/trends`、`/leaderboard`、`/dictionary`、`/messages`、`/friends`、`/chat/*`、`/admin`、`/lab*`、`/ai-assistant`、`/settings` 等由 `buildRoutes.tsx` 中的 `LegacyRedirect` 重定向到新地址，书签与外链不会失效。

### 组件分类与清单

**通用与领域组件（`src/components/`，共 92 个 `.tsx`）**

| 分类 | 数量 | 目录 | 组件清单 |
|------|------|------|----------|
| shadcn/ui 基础组件 | 50 | `components/ui/` | accordion、alert、alert-dialog、aspect-ratio、avatar、badge、breadcrumb、button、calendar、card、carousel、chart、checkbox、collapsible、command、dialog、drawer、dropdown-menu、form、input、input-otp、label、map、menubar、multi-select、navigation-menu、pagination、popover、progress、qrcodedataurl、radio-group、resizable、scroll-area、select、separator、sheet、sidebar、skeleton、slider、sonner、switch、table、tabs、textarea、toast、toaster、toggle、toggle-group、tooltip、video |
| 壳层与通用 | 9 | `components/common/` | AppErrorBoundary、AppNav、AppSwitcher、Footer、Header、PageHeader（含 PageBody）、PageMeta、ParallaxScene、ProtectedRoute |
| 工作台壳组件 | 3 | `components/common/workbench-shell/` | AppsDashboard、CommandPalette、NotificationBell |
| 对局组件 | 5 | `components/game/` | ErrorFeedback、GameCanvas、GameTutorial、GameUI、RoundDataDisplay |
| 趋势图表 | 3 | `components/trends/` | AccuracyChart、ErrorComparison、SpeedChart |
| 统计图表 | 2 | `components/stats/` | DataAnalysisDashboard、ErrorDistributionChart |
| 管理后台 | 17 | `components/admin/` | AdaptLogHistory、AdaptLogTrend、AdvancedConfigManagement、CharacterGenerationConfigEditor、CharacterStatsOverview、GameRecordManagement、GameRuleManagement、KeyConfusionManagement、LabManagement、LeaderboardManagement、MonsterConfigManagement、NotificationManagement、OperationLogView、RuleSimulator、SystemDictionaryManagement、SystemParamsManagement、UserManagement |
| 用户资料 | 3 | `components/profile/` | EditProfileDialog、SquareAvatar、UserAvatar |

**特性内组件（`src/features/`，共 11 个 `.tsx`）**

| 特性 | 组件 |
|------|------|
| `features/game` | `components/GameResultView` |
| `features/aichat` | `AiChatApp`、`CoachChat`、`ChatPanel`、`SessionList` |
| `features/im` | `SearchDialog`、`ForwardDialog`、`GroupDialogs`、`StickerPanel`、`mediaBubbles` |
| `features/social` | `AddFriendDialog` |
| `features/settings` | `SoundPreferenceSync` |

### 全局状态、数据流与实时通道

**全局状态**

| 上下文 | 文件 | 职责 |
|--------|------|------|
| `AuthContext` | `contexts/AuthContext.tsx` | 登录态、用户信息、令牌持久化、401 会话过期处理 |
| `GameConfigContext` | `contexts/GameConfigContext.tsx` | 对局配置、音效与用户偏好 |

`AuthContext` 与 `db/client.ts` 的协作：

1. 请求拦截器为非登录/注册/刷新接口附加 `Authorization: Bearer <token>`；
2. 响应为 401 且符合刷新条件时，经 `refreshSession` **单飞**刷新并重放原请求；
3. 刷新失败或无可刷新令牌时清理本地会话，并通过 `sessionEvents` 广播会话过期；
4. 响应体统一为 `ResultMessage<T>`，非 200 业务码转换为 `ApiError`。

```mermaid
sequenceDiagram
  participant V as 页面/特性
  participant S as services/*
  participant C as apiClient
  participant G as API 网关
  participant B as 后端微服务

  V->>S: 调用领域 API
  S->>C: axios 请求（自动附带 Bearer）
  C->>G: /api/v1/**
  G->>B: 路由到目标服务
  B-->>G: ResultMessage<T>
  G-->>C: HTTP 响应
  alt 401 且可刷新
    C->>C: 单飞 refresh，更新 token
    C->>G: 重放原请求
  end
  C-->>S: data
  S-->>V: 领域模型
```

**IM 实时通道**

`services/imSocket.ts` 维护全局唯一 WebSocket 连接，页面通过 `use-im-socket.ts` / `useChatSession` 以引用计数方式共享：

- 握手优先调用 `getWsTicket()` 获取一次性票据，避免长效 token 出现在 URL；
- 心跳间隔 25s，断线指数退避重连（1s → 15s）；
- 连接断开时聊天页降级为 REST 轮询，重连成功后立即刷新；
- 事件覆盖消息、已读、正在输入、在线状态、好友申请、撤回、ACK、未读、群变更等。

```mermaid
sequenceDiagram
  participant P as ChatPage
  participant H as useChatSession
  participant W as imSocket（单例）
  participant A as services/auth
  participant G as 网关 /ws/im

  P->>H: 打开会话
  H->>W: acquire()
  W->>A: getWsTicket()
  A-->>W: 一次性票据
  W->>G: WebSocket 握手
  G-->>W: MESSAGE / READ / TYPING / PRESENCE ...
  W-->>H: 事件回调
  H-->>P: 更新消息与未读
  P->>H: 离开会话
  H->>W: release()
  W->>G: 引用计数为 0 时断开
```

**AI 与远程应用**

- AI 对话为同步 HTTP：`services/ai.ts` 的 `postAiChat` 使用 60s 长超时；会话列表与历史消息分页分别由 `listAiConversations`、消息分页接口提供。
- AI 对话只有一套内核 `features/aichat`：`AiChatApp`（多会话、历史回看，默认首页）与 `CoachChat`（教练页单会话，清空即开新会话），共用 `useConversationMessages`、`ChatPanel` 与 `format.ts` 常量。后续接入独立智能体平台时可整体替换 Manifest，不影响其他应用。
- 远程应用：`registry.remote.ts` 拉取 `/api/v1/workbench/apps`，子应用通过 `/api/v1/auth/tickets` 签发一次性票据并代换为受限短期 token，由 `RemoteAppHost` 以 iframe 沙箱加载；Origin 白名单为空视为配置错误。

### 扩展方式

新增一个工作台应用：

1. 在 `src/workbench/apps/` 新建 `<id>.tsx`，声明 `id / title / basePath / routes / category / permissions`；
2. 在 `src/workbench/registry.ts` 注册并设置唯一 `order`；
3. 页面组件放入 `src/pages/`，业务逻辑下沉到 `src/features/`；
4. 新增 HTTP 接口时在 `src/services/<domain>.ts` 封装，禁止页面直接请求；
5. 如需兼容旧入口，在 `src/workbench/buildRoutes.tsx` 增加 `alias()`。

---

## 环境变量

复制 `.env.example` 为 `.env`。

| 变量 | 说明 | 默认值 |
|------|------|--------|
| `VITE_BACKEND_BASE_URL` | API 网关地址（后端统一入口，不含 `/api/v1`） | `http://localhost:8080` |
| `VITE_ENABLE_EXPERIMENTS` | 实验能力开关。设为 `true` 才注册 `/apps/lab` 路由并显示启动台入口；生产构建必须保持关闭 | 未设置（关闭） |
| `VITE_IM_WS_URL` | IM WebSocket 地址。不设置时由网关地址推导为 `ws://localhost:8080/ws/im`；握手优先使用一次性票据，票据获取失败时回退为 `token` 查询参数 | 自动推导 |

---

## 安装与运行

### 环境要求

- **Node.js ≥ 18**
- **pnpm ≥ 8**

### 步骤

1. **启动后端服务**

   后端需先启动基础设施（Nacos、MySQL、Redis）和各微服务，详见 [typingGame/README.md](../typingGame/README.md)。

2. **安装依赖**

   ```bash
   pnpm install
   ```

3. **开发模式**

   ```bash
   pnpm dev
   ```

4. **构建生产版本**

   ```bash
   pnpm build
   ```

5. **预览生产版本**

   ```bash
   pnpm preview
   ```

---

## 脚本说明

| 命令 | 说明 |
|------|------|
| `pnpm dev` | 启动开发服务器（Vite） |
| `pnpm build` | 构建生产版本 |
| `pnpm preview` | 预览生产构建 |
| `pnpm lint` | 代码检查（tsgo、Biome、Tailwind） |
| `pnpm test` | 运行单元测试（Vitest） |
| `pnpm test:watch` | 监听模式运行测试 |

---

## 路由与页面

> 页面实际挂载路径由 `src/workbench/apps/<id>.tsx` 的 manifest 决定（`basePath` + `routes`）。
> 启动台按 6 个应用组织：**键域**（`/apps/typing`）、**IM 即时通信**（`/apps/social`）、**AI 智能体**（`/apps/ai`）、**群体智能实验室**（`/apps/lab`）、**文明树**（`/apps/civ`）、**管理后台**（`/apps/admin`）；旧路径保留重定向别名。

| 路径 | 页面组件 | 功能 |
|------|----------|------|
| `/` | LauncherPage | 工作台启动台 |
| `/login` | LoginPage | 登录 |
| `/register` | RegisterPage | 注册 |
| `/apps/typing` | HomePage | 键域概览 |
| `/apps/typing/prepare` | PreparePage | 游戏准备 |
| `/apps/typing/game` | GamePage | 游戏进行中（沉浸式） |
| `/apps/typing/result` | ResultPage | 游戏结果 |
| `/apps/typing/profile` | ProfilePage | 用户资料与训练摘要 |
| `/apps/typing/trends` | TrendsPage | 趋势分析 |
| `/apps/typing/leaderboard` | LeaderboardPage | 排行榜 |
| `/apps/typing/dictionary` | DictionaryPage | 词库管理 |
| `/apps/ai` | AiChatPage | AI 智能体对话（多会话、历史回看） |
| `/apps/ai/coach` | AIAssistantPage | AI 训练顾问与摘要（旧 `/ai-assistant` 重定向至此） |
| `/apps/social`、`/apps/social/messages` | MessageCenterPage | 消息中心 |
| `/apps/social/friends` | FriendsPage | 好友列表 |
| `/apps/social/chat/:friendId` | ChatPage | 好友聊天（沉浸式） |
| `/apps/social/chat/group/:groupId` | ChatPage | 群聊（沉浸式） |
| `/apps/typing/settings` | SettingsPage | 设置 |
| `/apps/lab` | LabPage | 群体智能实验室 |
| `/apps/lab/history` | LabHistoryPage | 实验快照历史 |
| `/apps/lab/:algorithmId` | LabPage | 指定算法实验台 |
| `/apps/civ` | CivPage | 文明树 3D 技术文明时间轴（沉浸式） |
| `/apps/admin` | AdminPage | 管理后台 |

`/prepare`、`/game`、`/result`、`/profile`、`/trends`、`/leaderboard`、`/dictionary`、`/messages`、`/friends`、`/chat/*`、`/settings`、`/admin`、`/lab*` 等旧路径由 `src/workbench/buildRoutes.tsx` 的 `LegacyRedirect` 重定向到上表地址。

游戏模式常见值：**endless**（无尽适应）、**dictionary**（词源界定）、**limit**（限时冲刺）。

---

## API 服务层

API 服务按业务域拆分为独立模块，每个模块负责特定业务的接口调用，统一通过 API 网关路由到对应微服务：

| 模块 | 文件 | 职责 | 目标服务 |
|------|------|------|----------|
| 认证 | services/auth.ts | 登录、注册、令牌刷新 | auth-svc |
| 用户 | services/user.ts | 用户资料、设置 | user-svc |
| 游戏 | services/game.ts | 游戏核心、记录、配置、排行榜封装 | game-core-svc |
| 统计 | services/stats.ts | 数据统计、趋势分析 | game-core-svc |
| 词库 | services/dictionary.ts | 词库管理、单词查询 | dict-svc |
| 社交 | services/friends.ts / services/im.ts | 好友关系（user-svc）与消息、群聊（chat-svc）分域封装 | user-svc / chat-svc |
| AI | services/ai.ts | AI 对话、会话列表与历史消息分页、训练摘要 | ai-svc |
| 实验室 | services/lab.ts | 算法目录、参数预设、实验快照 | lab-svc |
| 工作台 | services/workbench.ts | 远程应用目录、应用票据签发与代换 | auth-svc |
| 实时通信 | services/imSocket.ts | IM WebSocket 单例、心跳、重连与事件分发 | chat-svc（网关 `/ws/im`） |
| 管理 | services/admin.ts | 管理后台接口 | admin-svc（代理各领域服务内部管理接口） |

各服务模块统一从 `db/client.ts` 导入 axios 实例，确保请求配置一致（自动附加 JWT、统一错误处理）。

### 统一错误处理

前端已实现统一的错误处理机制：

- `db/client.ts`：响应拦截器自动识别后端 `ResultMessage` 格式，转换为 `ApiError`
- `utils/index.ts`：提供 `isApiError`、`getErrorMessage`、`handleApiError`、`isAuthError` 工具函数
- `AuthContext.tsx`：自动处理 401 认证过期，清理 token 并跳转登录页

---

## 游戏引擎

游戏核心逻辑位于 `src/game/` 目录：

| 文件 | 职责 |
|------|------|
| GameEngine.ts | 游戏主循环、状态管理、回合与结算 |
| Monster.ts | 怪物实体、移动与受击 |
| MonsterGenerator.ts | 怪物生成与类型策略 |
| InputHandler.ts | 键盘输入、目标锁定与切换 |
| AdaptiveSystem.ts | 自适应难度与遗传进化 |
| DataAnalyzer.ts | 实时数据分析与逐键记录 |
| SoundSystem.ts | 音效管理 |
| dnaBar.ts | 遗传基因条数据 |
| particles.ts | 粒子效果 |
| cellShape.ts | 字符 / 怪物形状绘制 |
| inkPalette.ts | 墨色配色 |
| types.ts | 引擎共享类型 |

React 侧通过 `features/game/hooks/useGameSession.ts` 驱动引擎生命周期，`useFullscreen.ts` 管理沉浸式全屏，`components/game/GameCanvas.tsx` 使用 PixiJS 渲染，`GameUI.tsx`、`ErrorFeedback.tsx`、`RoundDataDisplay.tsx` 负责交互与反馈。

---

## 开发规范

- TypeScript 严格模式；函数组件 + Hooks。
- 提交前执行 `pnpm lint`；工具函数配合 `pnpm test`。
- 提交前缀建议：`feat`、`fix`、`docs`、`style`、`refactor`。
- UI 组件遵循 shadcn/ui 规范，使用 Tailwind CSS 原子化样式。
- API 服务按业务域拆分，避免超大文件。
- 新增服务模块时，确保 API 路径与后端路由一致（见路由表）。
- 管理后台已独立为 `admin-svc`，并转发到各领域服务内部管理接口；新增管理能力时优先在领域服务补内部接口，再由 `admin-svc` 代理。

---

## 许可证

MIT License

Copyright © 2026 打字进化游戏
