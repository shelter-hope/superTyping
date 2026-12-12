package com.typinggame.chat.service.impl;

import com.typinggame.chat.repository.FriendChatMessageRepository;
import com.typinggame.chat.repository.SystemNotificationRepository;
import com.typinggame.chat.repository.UserConversationRepository;
import com.typinggame.chat.service.InternalAdminService;
import com.typinggame.chat.service.notification.NotificationService;
import com.typinggame.common.admin.AdminFilter;
import com.typinggame.common.admin.AdminPageSupport;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.chat.entity.FriendChatMessage;
import com.typinggame.chat.entity.SystemNotification;
import com.typinggame.chat.entity.UserConversation;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 管理端内部用例：分页查询与配置维护，出站转 Map 快照。
 */
@Service
public class InternalAdminServiceImpl implements InternalAdminService {

    private final UserConversationRepository userConversationRepository;
    private final FriendChatMessageRepository friendChatMessageRepository;
    private final SystemNotificationRepository systemNotificationRepository;
    private final NotificationService notificationService;

    public InternalAdminServiceImpl(UserConversationRepository userConversationRepository,
                                    FriendChatMessageRepository friendChatMessageRepository,
                                    SystemNotificationRepository systemNotificationRepository,
                                    NotificationService notificationService) {
        this.userConversationRepository = userConversationRepository;
        this.friendChatMessageRepository = friendChatMessageRepository;
        this.systemNotificationRepository = systemNotificationRepository;
        this.notificationService = notificationService;
    }

    @Override
    public Map<String, Object> getUserConversations(int page, int pageSize, Integer userId) {
        AdminFilter<UserConversation> filter = AdminFilter.of(UserConversation.class).eq("userId", userId);
        return AdminPageSupport.pageMap("items", userConversationRepository.findAll(filter, pageable(page, pageSize, "id")));
    }

    @Override
    public Map<String, Object> getFriendChatMessages(int page, int pageSize, Integer conversationId) {
        AdminFilter<FriendChatMessage> filter = AdminFilter.of(FriendChatMessage.class).eq("conversationId", conversationId);
        return AdminPageSupport.pageMap("items", friendChatMessageRepository.findAll(filter, pageable(page, pageSize, "id")));
    }

    @Override
    public Map<String, Object> getSystemNotifications(int page, int pageSize, Integer userId, Integer notificationType, Boolean isRead) {
        AdminFilter<SystemNotification> filter = AdminFilter.of(SystemNotification.class)
                .eq("userId", userId).eq("notificationType", notificationType).eq("isRead", isRead);
        return AdminPageSupport.pageMap("items", systemNotificationRepository.findAll(filter, pageable(page, pageSize, "id")));
    }

    /** 后台发布委托给通知平台模块，保证与服务间发布共用同一套校验与落库规则。 */
    @Override
    @Transactional
    public int publishNotification(Integer userId, String title, String content, Integer notificationType) {
        return notificationService.publish(userId, title, content, notificationType, null, null);
    }

    @Override
    @Transactional
    public void deleteNotification(Integer id) {
        if (!systemNotificationRepository.existsById(id)) throw BusinessException.notFound("通知不存在");
        systemNotificationRepository.deleteById(id);
    }

    @Override
    public Map<String, Object> getOverview() {
        LocalDateTime todayStart = LocalDate.now().atStartOfDay();
        return AdminPageSupport.map(
                "messageCount", friendChatMessageRepository.count(),
                "messagesToday", friendChatMessageRepository.count(AdminFilter.of(FriendChatMessage.class).between("sendTime", todayStart, null)),
                "notificationCount", systemNotificationRepository.count());
    }

    private PageRequest pageable(int page, int pageSize, String sortDescField) {
        int p = Math.max(0, page - 1);
        int size = Math.min(200, Math.max(1, pageSize));
        return PageRequest.of(p, size, Sort.by(Sort.Direction.DESC, sortDescField));
    }
}
