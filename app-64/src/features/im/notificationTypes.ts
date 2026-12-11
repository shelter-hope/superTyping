/**
 * 系统通知子类型字典：与后端 system_notification.notification_type 一一对应。
 * 消息中心与后台通知管理共用同一份映射，避免两处硬编码漂移。
 */
export const NOTIFICATION_TYPE_NAMES: Record<number, string> = {
  1: '好友申请',
  2: '系统公告',
  3: '游戏奖励',
  4: '任务提醒',
  5: '异常通知',
};

/** 未知类型回退为「系统通知」，避免界面出现空标签。 */
export function notificationTypeName(type?: number | null): string {
  return (type != null ? NOTIFICATION_TYPE_NAMES[type] : undefined) ?? '系统通知';
}
