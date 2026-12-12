package com.typinggame.remote.client;

import com.typinggame.dto.notification.NotificationPublishDTO;
import com.typinggame.vo.ResultMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.RestTemplate;

/**
 * 通知平台服务间发布客户端（chat-svc /api/v1/internal/notifications）。
 *
 * <p>失败语义固定为 fail-soft：业务事件（好友申请、游戏奖励等）的通知属于旁路，
 * 发布失败只告警并返回 false，不得阻断已入库的主流程。调用方无需再自行 try/catch。
 */
public class NotificationRemoteClient {

    private static final Logger log = LoggerFactory.getLogger(NotificationRemoteClient.class);
    private static final String NOTIFICATIONS_PATH = "/api/v1/internal/notifications";

    private final RestTemplate restTemplate;
    private final String notificationsUrl;

    public NotificationRemoteClient(RestTemplate restTemplate, String chatSvcBaseUrl) {
        this.restTemplate = restTemplate;
        this.notificationsUrl = normalizeBaseUrl(chatSvcBaseUrl);
    }

    /** 允许传服务根地址或已含完整内部路径的地址，兼容各服务既有配置写法。 */
    private static String normalizeBaseUrl(String baseUrl) {
        String trimmed = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return trimmed.endsWith(NOTIFICATIONS_PATH) ? trimmed : trimmed + NOTIFICATIONS_PATH;
    }

    /** 发布通知；成功返回 true，下游异常/超时返回 false 并告警。 */
    public boolean publish(NotificationPublishDTO request) {
        try {
            restTemplate.postForEntity(notificationsUrl, request, ResultMessage.class);
            return true;
        } catch (RuntimeException exception) {
            log.warn("通知发布失败, url={}, receivers={}, reason={}",
                    notificationsUrl,
                    request == null || request.getUserIds() == null ? 0 : request.getUserIds().size(),
                    exception.getMessage());
            return false;
        }
    }
}
