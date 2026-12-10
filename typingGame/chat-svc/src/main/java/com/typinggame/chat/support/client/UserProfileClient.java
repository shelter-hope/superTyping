package com.typinggame.chat.support.client;

import com.typinggame.remote.client.UserProfileRemoteClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * user-svc 用户档案访问适配器：方法实现统一在 libs/remote（{@link UserProfileRemoteClient}），
 * 本类只负责装配 chatRestTemplate 与配置键，保留原类名以兼容既有调用方。
 */
@Component
public class UserProfileClient extends UserProfileRemoteClient {

    public UserProfileClient(RestTemplate chatRestTemplate,
                             @Value("${typinggame.remote.user-svc-base-url:${chat.user.base-url:http://user-svc/user-svc/api/v1/internal/users}}")
                             String baseUrl) {
        super(chatRestTemplate, baseUrl);
    }
}
