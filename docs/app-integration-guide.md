# 新应用接入指南（SOP）

> 工作台演进计划第六节的落地文档，**新应用接入的唯一权威 SOP**，随协议演进与 `.trae/rules/project-rules.md` 同步维护。
> 协议权威源码：`app-64/src/workbench/types.ts`；护栏：`app-64/src/workbench/registry.test.ts`。
> 历史文档 `docs/workbench/app-manifest.md`、`docs/workbench/extension-playbook.md` 为设计期初稿，协议以本文为准。

## 一、同仓应用接入（标准路径）

以接入一个新应用 `foo` 为例，按顺序执行：

### 1. 前置决策

| 决策项 | 规则 |
|---|---|
| 后端归属 | 端点落对应领域服务（用户/好友→user-svc、对局统计→game-core-svc、消息→chat-svc、词库→dict-svc、AI→ai-svc）；确需新服务再走服务立项，**禁止**为方便堆进 game-core-svc 或 admin-svc |
| 网关 | 复用现有服务则零改动；新服务需加路由（`PrefixPath=/<svc>` 与服务 `context-path` 配对，受 `GatewayRouteConsistencyTest` 守护）并同步后端 README |
| 数据库 | 新表建在归属服务（`typing_game_<domain>` 库，Flyway 迁移）；跨服务读走 `/api/v1/internal/**`，禁止同表多服务读写 |

### 2. 前端接入六步

1. **HTTP 层**：新建 `app-64/src/services/<domain>.ts`，仅经 `db/client` 的 `apiClient` 调后端；**禁止**在 pages/components/features 直接 axios/fetch，禁止 import 废弃的 `@/db/api`。
2. **领域逻辑**：新建 `app-64/src/features/<id>/`（hooks、纯函数、特性内组件）；页面只做编排。
3. **Manifest**：新建 `app-64/src/workbench/apps/<id>.tsx`：

   ```tsx
   import { defineApp } from '@/workbench/registry'; // 或按现有 manifest 的对象字面量风格

   export default {
     id: 'foo',
     title: '示例应用',
     blurb: '一句话说明',
     icon: 'Sparkles',           // lucide 名，壳层映射
     order: 70,                  // 与现有应用错开（护栏：唯一且升序）
     enabled: true,              // 或 (ctx) => boolean
     basePath: '/apps/foo',      // 护栏：与应用间互不为前缀
     homePath: '/apps/foo',
     // 启动台分组 + 数据域声明（注释说明归类依据）
     category: 'tool',           // 白名单：game | social | ai | tool | biz
     permissions: ['profile'],   // 白名单：profile | friends | stats | finance | admin；无敏感数据域可不声明
     routes: [
       { path: '', name: '示例首页', requireAuth: true },
     ],
   };
   ```

4. **注册**：在 `registry.ts` 导入并加入应用数组；启动台、AppSwitcher、命令面板**自动出现**，无需改 Shell。
5. **路由装配**：`buildRoutes.tsx` 已按 manifest 的 `routes` 自动生成；旧路径兼容走 `LegacyRedirect`（Navigate 别名）。
6. **可选能力**（按需，不加不影响接入）：
   - `activityProvider`：向启动台「最近活动」/命令面板供条目（返回 `ActivityItem[]`）。
   - `registerSearchProvider(appId, provider)`（`workbench/search.ts`）：向全局搜索（Ctrl+K）供条目。
   - `lifecycle`：进入/离开 `basePath` 的钩子（见第三节）。
   - `wbBus` 事件：跨应用通知（见第三节红线）。

### 3. 门禁（必须全绿）

```powershell
cd app-64
npm test        # registry 护栏测试随全量单测自动执行
npm run build
```

涉及后端：`cd typingGame; mvn -o test`；涉及迁移/部署另跑 `typingGame/deploy/verify-migrations.ps1`（必要时 `smoke.ps1`）。

## 二、Manifest 协议速查（Phase 1 冻结版）

| 字段 | 类型 | 约束（registry.test 守护） |
|---|---|---|
| `id` | string | 全局唯一 |
| `order` | number | 唯一且按升序排列 |
| `basePath` | string | 应用间互不为前缀；`homePath` 必须归属本应用 |
| `routes[].path` | string | 不以 `/` 开头；拼全路径后全局唯一 |
| `category` | `'game'\|'social'\|'ai'\|'tool'\|'biz'` | 枚举白名单（`APP_CATEGORIES`）；缺省归「未分类」置底 |
| `permissions` | `('profile'\|'friends'\|'stats'\|'finance'\|'admin')[]` | 枚举白名单（`APP_PERMISSIONS`）；声明应用所需数据域 |
| `lifecycle` | `{ onActivate?, onDeactivate? }` | 可选；`onActivate` 可返回清理函数 |
| `remote` | `{ entryUrl, allowedOrigins, sandbox: 'iframe' }` | 可选；`allowedOrigins` 必须为非空 Origin 白名单 |

协议变更流程：改 `types.ts` → 同步本表与 `registry.test.ts` 护栏 → 全量门禁 → 更新本文。

## 三、生命周期与事件总线（Phase 1-3 提供）

### 3.1 useAppLifecycle（框架接线，应用只声明钩子）

- Shell（AppShell）按当前路由 `findAppByPath` 解析归属应用并驱动钩子：进入 `basePath` 调 `onActivate(ctx)`，离开时**先执行 `onActivate` 返回的清理函数、再调 `onDeactivate(ctx)`**。
- `ctx: AppRuntimeCtx = { user, isAdmin, appId }`；应用内跳转不重复触发；未声明 `lifecycle` 的应用零行为。
- 应用侧只需在 manifest 里声明：

  ```ts
  lifecycle: {
    onActivate: (ctx) => {
      const off = something.subscribe(ctx.appId);
      return off; // 返回的清理函数会在 onDeactivate 之前被调用
    },
    onDeactivate: (ctx) => { /* 收尾 */ },
  }
  ```

### 3.2 wbBus 事件总线（类型化 + 页面卸载自动清理）

- **用途红线**：仅限**通知型事件**（告知「某事发生了」）；禁止当全局状态仓传可变数据，跨应用数据一律通过 `services/<domain>.ts` 重新拉取。
- 新事件必须先在 `workbench/bus.ts` 的 `WbBusEventMap` 登记载荷类型，未登记事件名无法通过类型检查：

  ```ts
  // bus.ts 登记表
  export interface WbBusEventMap {
    'friend-request-received': { requestId: number };
  }

  // 发布方（social 应用）
  wbBus.emit('social', 'friend-request-received', { requestId: 42 });

  // 订阅方（任意应用组件内；卸载自动退订）
  useWbEvent('social', 'friend-request-received', (e) => console.log(e.requestId));
  ```

## 四、远程应用接入（Phase 4 提供能力后生效）

> 状态：协议已冻结于 manifest `remote` 字段与计划 3.3 节；`RemoteAppHost` 通用宿主与票据交换端点在 Phase 4 交付，本节先行约定流程。

**前置门槛（安全，缺一不接）**：应用方独立部署、独立域名/端口、独立数据库；HTTPS；接入审批 = 服务端远程清单配置 + permissions 授权——**平台侧无清单配置即不出现入口**。

流程：

1. 应用方按「票据交换协议」实现：`POST /api/v1/auth/tickets/exchange`（一次性 ticket → 短时效 token）+ postMessage 握手（握手 / 上下文 / 路由 / 登出四类消息，协议见计划 3.3 节）。
2. 平台侧：网关加远程应用路由（路径白名单）；`registry.remote.ts` 配置清单（id / entryUrl / allowedOrigins / permissions）；应用零平台代码，由 `RemoteAppHost` 通用宿主承载。
3. 数据边界：平台不碰远程应用数据，仅传身份上下文。
4. CSP/沙箱：iframe `sandbox` 精确枚举 + Origin 白名单校验（沿用 chat-svc WS 握手 Origin 校验模式）。

**护栏**：远程清单变更需 code review + 部署配置双确认；清单删除即下线（回滚点）。

## 五、护栏与维护

- `registry.test.ts` 护栏全量单测必须通过（id/order 唯一、basePath 前缀、枚举白名单、homePath 归属、路由唯一、remote Origin 白名单、enabledApps 过滤稳定序）。
- 新增消费方使用 `wbBus` 前先评审用途是否属「通知型事件」。
- 本文与协议源码、护栏测试三方不一致时，以源码为准并立即修订本文。
