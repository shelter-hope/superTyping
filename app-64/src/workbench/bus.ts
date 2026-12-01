/**
 * 工作台事件总线（wbBus）：跨应用的「通知类事件」发布/订阅，类型化、页面卸载自动清理。
 * 用途边界（计划风险项 R6）：仅限通知型事件（告知「某事发生了」，如好友请求到达），
 * 禁止当作全局状态仓传递可变数据；跨应用数据一律通过 services 重新拉取，避免应用间状态耦合。
 */
import { useEffect } from 'react';

/**
 * 事件类型登记表：key=事件名、value=事件载荷类型。
 * 新增事件必须先在此登记，未登记事件名无法通过类型检查——
 * 以编译期约束替代口头约定，防止裸 string 事件扩散。
 * 当前无消费方（Phase 1-3 仅交付能力），首个消费方接入时登记首个事件。
 */
// eslint-disable-next-line @typescript-eslint/no-empty-interface
export interface WbBusEventMap {}

/** 内部订阅句柄表：key 为 `appId::事件名`；never 参数使任意具体签名都可收窄存入 */
const handlers = new Map<string, Set<(event: never) => void>>();

const busKey = (appId: string, type: string) => `${appId}::${type}`;

/**
 * 按 (appId, 事件名) 订阅：同一事件可多订阅者；返回退订函数（幂等，重复调用安全）。
 * React 场景请优先使用 useWbEvent，由 effect cleanup 保证页面卸载自动清理。
 */
function on<K extends keyof WbBusEventMap>(
  appId: string,
  type: K,
  handler: (event: WbBusEventMap[K]) => void
): () => void {
  const key = busKey(appId, String(type));
  let list = handlers.get(key);
  if (!list) {
    list = new Set();
    handlers.set(key, list);
  }
  list.add(handler as (event: never) => void);
  return () => {
    const current = handlers.get(key);
    if (!current) return;
    current.delete(handler as (event: never) => void);
    if (current.size === 0) handlers.delete(key);
  };
}

/** 向指定应用广播事件：遍历快照分发（处理中退订不影响本轮）；单订阅者异常有日志且不中断广播 */
function emit<K extends keyof WbBusEventMap>(appId: string, type: K, event: WbBusEventMap[K]): void {
  const list = handlers.get(busKey(appId, String(type)));
  if (!list) return;
  for (const handler of [...list]) {
    try {
      (handler as (e: WbBusEventMap[K]) => void)(event);
    } catch (error) {
      // 公共总线不因单个订阅者异常中断广播，但不静默：记录 appId/type 便于定位
      console.error(`[wbBus] 订阅者处理事件失败 (${appId}::${String(type)}):`, error);
    }
  }
}

/** 统一门面：调用方只经 wbBus 收发，禁止绕过直接操作内部订阅句柄表 */
export const wbBus = { on, emit };

/**
 * React 绑定 hook：组件内订阅、卸载（effect cleanup）自动退订——「页面卸载自动清理」的落点。
 * handler 建议保持稳定引用（组件内声明或 useMemo）；引用变化会退订重订，语义无副作用。
 */
export function useWbEvent<K extends keyof WbBusEventMap>(
  appId: string,
  type: K,
  handler: (event: WbBusEventMap[K]) => void
) {
  useEffect(() => wbBus.on(appId, type, handler), [appId, type, handler]);
}
