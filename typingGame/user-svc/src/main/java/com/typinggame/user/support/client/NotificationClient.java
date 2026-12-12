package com.typinggame.user.support.client;

import com.typinggame.remote.client.NotificationRemoteClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * 通知平台发布适配器：方法实现统一在 libs/remote，本类只装配 userRestTemplate 与 chat-svc 地址。
 * 好友申请等业务事件据此写入统一通知中心；失败只告警，不影响申请主流程。
 */
@Component
public class NotificationClient extends NotificationRemoteClient {

    public NotificationClient(RestTemplate userRestTemplate,
                              @Value("${typinggame.remote.chat-svc-base-url:${user.chat.base-url:http://chat-svc/chat-svc/api/v1/internal/notifications}}")
                              String baseUrl) {
        super(userRestTemplate, baseUrl);
    }
}
