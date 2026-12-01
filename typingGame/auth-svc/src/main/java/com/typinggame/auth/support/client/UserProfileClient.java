package com.typinggame.auth.support.client;

import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.user.UserProfileDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * 跨服务客户端：auth-svc → user-svc 用户主数据（/api/v1/internal/users/**）。
 * 失败降级策略（Phase 2.2 约定）：
 *  - getByUsername/getById：登录/刷新的身份查证依赖此调用，非 404 失败一律抛业务异常（fail-closed，
 *    不可静默放行）；调用方对“资料 enrich 失败”可自行降级为仅含 userId 的 UserDTO。
 *  - createUser：注册主链路，失败直接终止注册。
 *  - deleteUser / touchLastLogin：补偿与旁路写，尽力而为，失败仅 warn 不影响主流程。
 */
@Component
public class UserProfileClient {

    private static final Logger log = LoggerFactory.getLogger(UserProfileClient.class);

    private final RestTemplate authRestTemplate;
    private final String userSvcBaseUrl;

    public UserProfileClient(@Autowired RestTemplate authRestTemplate,
                             @Value("${auth.client.user-svc-base-url:http://user-svc/user-svc}") String userSvcBaseUrl) {
        this.authRestTemplate = authRestTemplate;
        this.userSvcBaseUrl = userSvcBaseUrl;
    }

    /**
     * 按用户名解析用户档案。返回 null 表示用户不存在（404）；
     * 网络/5xx 抛 BusinessException(500)，由调用方决定拦截主流程。
     */
    public UserProfileDTO getByUsername(String username) {
        try {
            return authRestTemplate.getForEntity(
                    userSvcBaseUrl + "/api/v1/internal/users/username/" + username,
                    UserProfileDTO.class).getBody();
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode().value() == 404) {
                return null;
            }
            throw wrap(e, "按用户名查询用户失败");
        } catch (Exception e) {
            throw wrap(e, "按用户名查询用户失败");
        }
    }

    /** 按 userId 取档案；404 → null，失败同 getByUsername。 */
    public UserProfileDTO getById(Integer userId) {
        try {
            return authRestTemplate.getForEntity(
                    userSvcBaseUrl + "/api/v1/internal/users/" + userId,
                    UserProfileDTO.class).getBody();
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode().value() == 404) {
                return null;
            }
            throw wrap(e, "查询用户档案失败");
        } catch (Exception e) {
            throw wrap(e, "查询用户档案失败");
        }
    }

    /**
     * 注册流程建用户主数据（user-svc 内部同事务完成注册初始化）。
     * 409 → 用户名已存在；其余失败包装为业务异常终止注册。
     */
    public UserProfileDTO createUser(String username, String nickname) {
        // 请求体与 user-svc InternalUserCreateDTO 字段对齐；跨服务仅共享 JSON 契约，不共享 DTO 类
        Map<String, String> body = Map.of("username", username, "nickname", nickname);
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            return authRestTemplate.exchange(
                    userSvcBaseUrl + "/api/v1/internal/users",
                    HttpMethod.POST,
                    new HttpEntity<>(body, headers),
                    UserProfileDTO.class).getBody();
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode().value() == 409) {
                throw BusinessException.badRequest("用户名已存在");
            }
            throw wrap(e, "创建用户失败");
        } catch (Exception e) {
            throw wrap(e, "创建用户失败");
        }
    }

    /** 注册补偿删除：失败仅 warn（残留账号下次同名注册会被 409 拦截，可人工清理）。 */
    public void deleteUser(Integer userId) {
        try {
            authRestTemplate.exchange(
                    userSvcBaseUrl + "/api/v1/internal/users/" + userId,
                    HttpMethod.DELETE, null, Map.class);
        } catch (Exception e) {
            log.warn("注册补偿删除用户失败, userId={}", userId, e);
        }
    }

    /** 登录成功后刷新 user_info.last_login_time：尽力调用，失败仅 warn。 */
    public void touchLastLogin(Integer userId) {
        try {
            authRestTemplate.exchange(
                    userSvcBaseUrl + "/api/v1/internal/users/" + userId + "/last-login",
                    HttpMethod.POST, null, Map.class);
        } catch (Exception e) {
            log.warn("刷新最近登录时间失败, userId={}", userId, e);
        }
    }

    /** 把底层异常包装为业务异常，避免原始 RestClientException 直接穿透到 Controller 层。 */
    private BusinessException wrap(Exception e, String message) {
        log.error("{}: {}", message, e.getMessage());
        return new BusinessException(500, message + "，请稍后重试");
    }
}
