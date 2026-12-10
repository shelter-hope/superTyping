package com.typinggame.remote.client;

import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.user.DailyStatsUpdateDTO;
import com.typinggame.dto.user.UserGameSummaryDTO;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.dto.user.UserProfilesQueryDTO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * user-svc 内部用户接口的唯一实现（/api/v1/internal/users/**），供各服务通过薄适配器复用。
 *
 * <p>失败语义按方法固定，调用方无需再各自实现：
 * <ul>
 *   <li>读档案 {@link #fetchProfile}/{@link #fetchProfiles}/{@link #allUserIds}/{@link #exists}：fail-open，
 *       失败按「不存在」降级并告警，保证对局、聊天、AI 主链路不因下游抖动中断；</li>
 *   <li>身份查证 {@link #getByUsername}/{@link #getById}：fail-closed（404 视为不存在），其余失败抛业务异常；</li>
 *   <li>写档案 {@link #createUser}：注册主链路，失败直接抛业务异常；</li>
 *   <li>旁路写 {@link #applyGameSummary}/{@link #upsertDailyStats}/{@link #deleteUser}/{@link #touchLastLogin}：
 *       失败仅告警，不影响已入库结果。</li>
 * </ul>
 *
 * <p>非线程安全问题：仅持有不可变配置与线程安全的 RestTemplate，可安全单例使用。
 */
public class UserProfileRemoteClient {

    private static final Logger log = LoggerFactory.getLogger(UserProfileRemoteClient.class);

    /** user-svc 内部用户接口的固定路径；传入的 base-url 只允许是服务根地址或已含该后缀的完整地址。 */
    private static final String USERS_PATH = "/api/v1/internal/users";

    private final RestTemplate restTemplate;
    private final String usersBaseUrl;

    public UserProfileRemoteClient(RestTemplate restTemplate, String userSvcBaseUrl) {
        this.restTemplate = restTemplate;
        this.usersBaseUrl = normalizeBaseUrl(userSvcBaseUrl);
    }

    /** 容错配置：允许传 http://user-svc/user-svc，也允许各服务沿用已含 /api/v1/internal/users 的旧配置。 */
    private static String normalizeBaseUrl(String baseUrl) {
        String trimmed = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return trimmed.endsWith(USERS_PATH) ? trimmed : trimmed + USERS_PATH;
    }

    /** 查询单个用户公开档案；用户不存在或下游异常返回 null（fail-open）。 */
    public UserProfileDTO fetchProfile(Integer userId) {
        if (userId == null) {
            return null;
        }
        try {
            return restTemplate.getForObject(usersBaseUrl + "/" + userId, UserProfileDTO.class);
        } catch (HttpClientErrorException.NotFound exception) {
            log.warn("user-svc 用户不存在：userId={}", userId);
            return null;
        } catch (Exception exception) {
            log.warn("user-svc 用户档案查询失败，按用户不存在降级：userId={}, error={}",
                    userId, exception.getMessage());
            return null;
        }
    }

    /** 批量查询用户档案，返回 userId -> 档案；下游异常时返回空 Map。 */
    public Map<Integer, UserProfileDTO> fetchProfiles(Collection<Integer> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<Integer> userIds = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (userIds.isEmpty()) {
            return Map.of();
        }
        try {
            UserProfileDTO[] profiles = restTemplate.postForObject(
                    usersBaseUrl + "/batch", new UserProfilesQueryDTO(userIds), UserProfileDTO[].class);
            if (profiles == null) {
                return Map.of();
            }
            Map<Integer, UserProfileDTO> result = new LinkedHashMap<>();
            for (UserProfileDTO profile : profiles) {
                if (profile != null && profile.getUserId() != null) {
                    result.put(profile.getUserId(), profile);
                }
            }
            return result;
        } catch (Exception exception) {
            log.warn("user-svc 用户档案批量查询失败，按无数据处理：userIds={}, error={}",
                    userIds, exception.getMessage());
            return Map.of();
        }
    }

    /** 查询全量用户 ID；下游异常时返回空 List。 */
    public List<Integer> allUserIds() {
        try {
            Integer[] userIds = restTemplate.getForObject(usersBaseUrl + "/ids", Integer[].class);
            return userIds == null ? List.of() : Arrays.asList(userIds);
        } catch (Exception exception) {
            log.warn("user-svc 全量用户 ID 查询失败，按空列表降级：error={}", exception.getMessage());
            return List.of();
        }
    }

    /** 判断用户是否存在；下游异常时返回 false。 */
    public boolean exists(Integer userId) {
        if (userId == null) {
            return false;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> body = restTemplate.getForObject(
                    usersBaseUrl + "/" + userId + "/exists", Map.class);
            return body != null && Boolean.TRUE.equals(body.get("exists"));
        } catch (Exception exception) {
            log.warn("user-svc 用户存在性查询失败，按不存在降级：userId={}, error={}",
                    userId, exception.getMessage());
            return false;
        }
    }

    /**
     * 按用户名解析用户档案（登录/刷新的身份查证，fail-closed）。
     * 返回 null 表示用户不存在（404）；网络/5xx 抛 BusinessException(500)。
     */
    public UserProfileDTO getByUsername(String username) {
        try {
            return restTemplate.getForEntity(
                    usersBaseUrl + "/username/" + username, UserProfileDTO.class).getBody();
        } catch (HttpStatusCodeException exception) {
            if (exception.getStatusCode().value() == 404) {
                return null;
            }
            throw wrap(exception, "按用户名查询用户失败");
        } catch (Exception exception) {
            throw wrap(exception, "按用户名查询用户失败");
        }
    }

    /** 按 userId 取档案（fail-closed）；404 → null，其余失败抛业务异常。 */
    public UserProfileDTO getById(Integer userId) {
        try {
            return restTemplate.getForEntity(usersBaseUrl + "/" + userId, UserProfileDTO.class).getBody();
        } catch (HttpStatusCodeException exception) {
            if (exception.getStatusCode().value() == 404) {
                return null;
            }
            throw wrap(exception, "查询用户档案失败");
        } catch (Exception exception) {
            throw wrap(exception, "查询用户档案失败");
        }
    }

    /**
     * 注册流程建用户主数据（user-svc 内部同事务完成注册初始化）。
     * 409 → 用户名已存在；其余失败包装为业务异常终止注册。
     */
    public UserProfileDTO createUser(String username, String nickname) {
        // 请求体与 user-svc InternalUserCreateDTO 字段对齐；跨服务仅共享 JSON 契约
        Map<String, String> body = Map.of("username", username, "nickname", nickname);
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            return restTemplate.exchange(
                    usersBaseUrl,
                    HttpMethod.POST,
                    new HttpEntity<>(body, headers),
                    UserProfileDTO.class).getBody();
        } catch (HttpStatusCodeException exception) {
            if (exception.getStatusCode().value() == 409) {
                throw BusinessException.badRequest("用户名已存在");
            }
            throw wrap(exception, "创建用户失败");
        } catch (Exception exception) {
            throw wrap(exception, "创建用户失败");
        }
    }

    /** 注册补偿删除：失败仅 warn（残留账号下次同名注册会被 409 拦截，可人工清理）。 */
    public void deleteUser(Integer userId) {
        try {
            restTemplate.exchange(usersBaseUrl + "/" + userId, HttpMethod.DELETE, null, Map.class);
        } catch (Exception exception) {
            log.warn("注册补偿删除用户失败, userId={}", userId, exception);
        }
    }

    /** 登录成功后刷新 user_info.last_login_time：尽力调用，失败仅 warn。 */
    public void touchLastLogin(Integer userId) {
        try {
            restTemplate.exchange(usersBaseUrl + "/" + userId + "/last-login", HttpMethod.POST, null, Map.class);
        } catch (Exception exception) {
            log.warn("刷新最近登录时间失败, userId={}", userId, exception);
        }
    }

    /** 回写一局汇总（最佳成绩判定与总场数累加在 user-svc 完成）：失败仅 warn。 */
    public void applyGameSummary(Integer userId, UserGameSummaryDTO summary) {
        if (userId == null || summary == null) {
            return;
        }
        try {
            restTemplate.postForEntity(usersBaseUrl + "/" + userId + "/game-summary", summary, UserProfileDTO.class);
        } catch (Exception exception) {
            log.warn("applyGameSummary({}) failed: {}", userId, exception.getMessage());
        }
    }

    /** 累加一局对局统计（加权均值、峰值与场次累加在 user-svc 完成）：失败仅 warn。 */
    public void upsertDailyStats(Integer userId, DailyStatsUpdateDTO update) {
        if (userId == null || update == null) {
            return;
        }
        try {
            restTemplate.postForEntity(usersBaseUrl + "/" + userId + "/daily-stats", update, Map.class);
        } catch (Exception exception) {
            log.warn("upsertDailyStats({}) failed: {}", userId, exception.getMessage());
        }
    }

    /** 把底层异常包装为业务异常，避免原始 RestClientException 直接穿透到 Controller 层。 */
    private BusinessException wrap(Exception exception, String message) {
        log.error("{}: {}", message, exception.getMessage());
        return new BusinessException(500, message + "，请稍后重试");
    }
}
