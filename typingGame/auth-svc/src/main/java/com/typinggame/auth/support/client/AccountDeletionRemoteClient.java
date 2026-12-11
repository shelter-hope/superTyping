package com.typinggame.auth.support.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * 账号注销跨服务清理客户端：按服务调用内部删除接口，返回失败服务清单供编排方决定是否继续删除本地凭证。
 *
 * <p>失败策略：单个服务失败不中断其余服务（尽量多清理），最终由编排方统一回报失败清单；
 * 内部接口均幂等，用户重试时会再次覆盖未清理成功的服务。</p>
 */
@Component
public class AccountDeletionRemoteClient {

    private static final Logger log = LoggerFactory.getLogger(AccountDeletionRemoteClient.class);
    private static final String ACCOUNT_PATH = "/api/v1/internal/accounts/";
    private static final String USER_PATH = "/api/v1/internal/users/";

    private final RestTemplate restTemplate;
    private final String userSvcBaseUrl;
    private final String gameCoreBaseUrl;
    private final String chatBaseUrl;
    private final String aiBaseUrl;
    private final String dictBaseUrl;
    private final String adminBaseUrl;

    public AccountDeletionRemoteClient(@Qualifier("accountDeletionRestTemplate") RestTemplate restTemplate,
                                       @Value("${auth.client.user-svc-base-url:http://user-svc:8081/user-svc}")
                                       String userSvcBaseUrl,
                                       @Value("${auth.client.game-core-svc-base-url:http://game-core-svc:8082/game-core-svc}")
                                       String gameCoreBaseUrl,
                                       @Value("${auth.client.chat-svc-base-url:http://chat-svc:8084/chat-svc}")
                                       String chatBaseUrl,
                                       @Value("${auth.client.ai-svc-base-url:http://ai-svc:8083/ai-svc}")
                                       String aiBaseUrl,
                                       @Value("${auth.client.dict-svc-base-url:http://dict-svc:8087/dict-svc}")
                                       String dictBaseUrl,
                                       @Value("${auth.client.admin-svc-base-url:http://admin-svc:8085/admin-svc}")
                                       String adminBaseUrl) {
        this.restTemplate = restTemplate;
        this.userSvcBaseUrl = userSvcBaseUrl;
        this.gameCoreBaseUrl = gameCoreBaseUrl;
        this.chatBaseUrl = chatBaseUrl;
        this.aiBaseUrl = aiBaseUrl;
        this.dictBaseUrl = dictBaseUrl;
        this.adminBaseUrl = adminBaseUrl;
    }

    /**
     * 逐个服务清理用户数据。
     *
     * @return 失败服务名列表；空列表表示全部成功。user-svc 放在最后，尽量延后删除资料主数据。
     */
    public List<String> deleteRemoteData(Integer userId) {
        List<String> failed = new ArrayList<>();
        call(failed, "game-core-svc", gameCoreBaseUrl + ACCOUNT_PATH + userId);
        call(failed, "chat-svc", chatBaseUrl + ACCOUNT_PATH + userId);
        call(failed, "ai-svc", aiBaseUrl + ACCOUNT_PATH + userId);
        call(failed, "dict-svc", dictBaseUrl + ACCOUNT_PATH + userId);
        call(failed, "admin-svc", adminBaseUrl + ACCOUNT_PATH + userId);
        call(failed, "user-svc", userSvcBaseUrl + USER_PATH + userId);
        return failed;
    }

    private void call(List<String> failed, String serviceName, String url) {
        try {
            restTemplate.delete(url);
        } catch (HttpStatusCodeException exception) {
            log.warn("账号注销调用失败, service={}, url={}, status={}, body={}",
                    serviceName, url, exception.getStatusCode().value(), exception.getResponseBodyAsString());
            failed.add(serviceName);
        } catch (RuntimeException exception) {
            log.warn("账号注销调用异常, service={}, url={}", serviceName, url, exception);
            failed.add(serviceName);
        }
    }
}
