package com.typinggame.chat.service.notification;

import com.typinggame.chat.entity.SystemNotification;
import com.typinggame.chat.repository.SystemNotificationRepository;
import com.typinggame.chat.support.client.UserProfileClient;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.notification.NotificationPublishDTO;
import com.typinggame.enums.NotificationType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 通知平台模块的统一发布入口：后台公告与服务间业务事件都从这里落库，
 * 保证标题/内容校验、类型归一、过期与关联业务字段一致。
 *
 * <p>边界：本类只负责「通知」持久化，不负责 IM 消息与实时推送；查询/已读在
 * {@code NotificationQueryService}。接收人语义：userId 为空表示全体用户（仅后台发布），
 * 服务间发布必须显式给出接收人，避免误广播。
 */
@Service
public class NotificationService {

    /** 单次服务间发布接收人上限，防止误用导致一次写入过多行。 */
    static final int MAX_RECEIVERS = 1000;

    private final SystemNotificationRepository repository;
    private final UserProfileClient userProfileClient;

    public NotificationService(SystemNotificationRepository repository,
                               UserProfileClient userProfileClient) {
        this.repository = repository;
        this.userProfileClient = userProfileClient;
    }

    /**
     * 后台发布：userId 为空时向全体用户广播；单用户发布前校验用户存在。
     */
    @Transactional
    public int publish(Integer userId, String title, String content, Integer notificationType,
                       Integer businessId, LocalDateTime expireTime) {
        validateContent(title, content);
        List<Integer> receivers;
        if (userId == null) {
            receivers = userProfileClient.allUserIds();
        } else {
            if (!userProfileClient.exists(userId)) {
                throw BusinessException.notFound("用户不存在: " + userId);
            }
            receivers = List.of(userId);
        }
        return saveReceivers(receivers, title, content, resolveType(notificationType), businessId, expireTime);
    }

    /**
     * 服务间发布：接收人由调用方确定，不再逐人查存在性；
     * 失败语义由调用方决定，业务旁路失败只告警，不得阻断主流程。
     */
    @Transactional
    public int publishToUsers(NotificationPublishDTO request) {
        if (request == null || request.getUserIds() == null || request.getUserIds().isEmpty()) {
            throw BusinessException.badRequest("接收人不能为空");
        }
        if (request.getUserIds().size() > MAX_RECEIVERS) {
            throw BusinessException.badRequest("单次接收人不能超过 " + MAX_RECEIVERS + " 个");
        }
        validateContent(request.getTitle(), request.getContent());
        return saveReceivers(request.getUserIds(), request.getTitle(), request.getContent(),
                resolveType(request.getNotificationType()), request.getBusinessId(), request.getExpireTime());
    }

    private int saveReceivers(List<Integer> receivers, String title, String content, int type,
                              Integer businessId, LocalDateTime expireTime) {
        LocalDateTime now = LocalDateTime.now();
        List<SystemNotification> rows = receivers.stream().map(userId -> {
            SystemNotification notification = new SystemNotification();
            notification.setUserId(userId);
            notification.setNotificationType(type);
            notification.setNotificationTitle(title.trim());
            notification.setNotificationContent(content.trim());
            notification.setBusinessId(businessId);
            notification.setIsRead(false);
            notification.setIsPersistent(true);
            notification.setExpireTime(expireTime);
            notification.setSendTime(now);
            notification.setCreateTime(now);
            return notification;
        }).toList();
        repository.saveAll(rows);
        return rows.size();
    }

    /** 未指定类型时按系统公告；未知类型直接拒绝，避免前后端字典漂移后出现无标签通知。 */
    private static int resolveType(Integer notificationType) {
        if (notificationType == null) {
            return NotificationType.defaultType().getCode();
        }
        NotificationType type = NotificationType.fromCode(notificationType);
        if (type == null) {
            throw BusinessException.badRequest("不支持的通知类型: " + notificationType);
        }
        return type.getCode();
    }

    private static void validateContent(String title, String content) {
        if (title == null || title.isBlank() || title.length() > 100) {
            throw BusinessException.badRequest("标题必须为 1-100 个字符");
        }
        if (content == null || content.isBlank() || content.length() > 500) {
            throw BusinessException.badRequest("内容必须为 1-500 个字符");
        }
    }
}
