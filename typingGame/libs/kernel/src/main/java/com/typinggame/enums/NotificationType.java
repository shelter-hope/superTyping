package com.typinggame.enums;

import lombok.Getter;

/**
 * 通知类型统一契约（对应 system_notification.notification_type）。
 *
 * <p>服务间发布通知时只允许使用本枚举，禁止再散落写 1-5 魔法数字；新增类型需同步
 * 前端通知标签映射与数据库注释。
 */
@Getter
public enum NotificationType {
    FRIEND_REQUEST(1, "好友申请"),
    SYSTEM_ANNOUNCEMENT(2, "系统公告"),
    GAME_REWARD(3, "游戏奖励"),
    TASK_REMINDER(4, "任务提醒"),
    EXCEPTION(5, "异常通知");

    private final int code;
    private final String label;

    NotificationType(int code, String label) {
        this.code = code;
        this.label = label;
    }

    /** 按数据库值解析；未知值返回 null，由调用方决定降级或拒绝。 */
    public static NotificationType fromCode(Integer code) {
        if (code == null) {
            return null;
        }
        for (NotificationType type : values()) {
            if (type.code == code) {
                return type;
            }
        }
        return null;
    }

    /** 系统公告是后台发布通知的默认类型。 */
    public static NotificationType defaultType() {
        return SYSTEM_ANNOUNCEMENT;
    }
}
