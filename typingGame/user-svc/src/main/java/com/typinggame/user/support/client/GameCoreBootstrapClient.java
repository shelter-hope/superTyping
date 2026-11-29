package com.typinggame.user.support.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

/**
 * 调用 game-core 内部 bootstrap：新用户注册后初始化对局/模型/怪物侧配置。
 * 失败只告警，不回滚 user-svc 已写入的账号与偏好。
 */
@Component
public class GameCoreBootstrapClient {
    private static final Logger log = LoggerFactory.getLogger(GameCoreBootstrapClient.class);

    private final RestTemplate restTemplate;
    private final String gameCoreBaseUrl;

    public GameCoreBootstrapClient(RestTemplate userRestTemplate,
                                   @Value("${user.bootstrap.game-core-base-url:http://game-core-svc/game-core-svc}")
                                   String gameCoreBaseUrl) {
        this.restTemplate = userRestTemplate;
        this.gameCoreBaseUrl = gameCoreBaseUrl.endsWith("/")
                ? gameCoreBaseUrl.substring(0, gameCoreBaseUrl.length() - 1)
                : gameCoreBaseUrl;
    }

    public void bootstrapUser(Integer userId) {
        if (userId == null) {
            return;
        }
        try {
            restTemplate.postForEntity(gameCoreBaseUrl + "/api/v1/internal/bootstrap-user/" + userId, null, Void.class);
        } catch (Exception e) {
            log.error("game-core bootstrap failed for userId={}", userId, e);
        }
    }
}
