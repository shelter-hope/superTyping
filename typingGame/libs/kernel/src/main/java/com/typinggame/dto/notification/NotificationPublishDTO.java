package com.typinggame.dto.notification;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 服务间通知发布契约：调用方显式指定接收用户与内容，接收方负责持久化与去重。
 *
 * <p>用于好友事件、游戏奖励、任务提醒等业务触达；系统公告的大批量发布仍走管理端，
 * 避免单次请求携带过多接收人。失败语义由调用方决定（业务旁路失败只告警，不阻断主流程）。
 */
@Data
public class NotificationPublishDTO {

    /** 接收用户ID；为空时由接收方按「广播」处理，仅管理端允许。 */
    private List<Integer> userIds;

    /** 通知类型，见 {@link com.typinggame.enums.NotificationType}；为空按系统公告处理。 */
    private Integer notificationType;

    private String title;

    private String content;

    /** 关联业务ID（好友申请ID、对局记录ID等），用于前端跳转与去重。 */
    private Integer businessId;

    /** 过期时间；为空表示不自动过期。 */
    private LocalDateTime expireTime;
}
