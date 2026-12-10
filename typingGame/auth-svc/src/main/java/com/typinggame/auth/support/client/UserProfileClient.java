package com.typinggame.auth.support.client;

import com.typinggame.remote.client.UserProfileRemoteClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * user-svc 用户档案访问适配器：方法实现统一在 libs/remote（{@link UserProfileRemoteClient}）。
 *
 * <p>认证链路的失败语义由被调方法名表达：getByUsername/getById/createUser 为 fail-closed，
 * deleteUser/touchLastLogin 为尽力而为，无需在本类重复实现。配置键兼容旧的
 * {@code auth.client.user-svc-base-url}（服务根地址），由共享客户端补齐内部接口路径。
 */
@Component
public class UserProfileClient extends UserProfileRemoteClient {

    public UserProfileClient(@Autowired RestTemplate authRestTemplate,
                             @Value("${typinggame.remote.user-svc-base-url:${auth.client.user-svc-base-url:http://user-svc/user-svc}}")
                             String userSvcBaseUrl) {
        super(authRestTemplate, userSvcBaseUrl);
    }
}
