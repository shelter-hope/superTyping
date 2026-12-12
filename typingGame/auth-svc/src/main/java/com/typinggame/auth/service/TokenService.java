package com.typinggame.auth.service;

import com.typinggame.dto.auth.TokenResponseDTO;
import com.typinggame.dto.user.UserDTO;
import com.typinggame.dto.user.UserProfileDTO;

/**
 * 令牌领域服务：刷新、吊销与统一的双 token 响应组装。
 * token 语义与 user-svc 迁移前完全一致（同 claims/同密钥），服务端校验零改动。
 */
public interface TokenService {

    /** 刷新令牌：校验 refresh 类型 + 未吊销 + 用户可用，重新签发双 token。 */
    TokenResponseDTO refreshToken(String refreshToken);

    /** 吊销 access/refresh 双 token（幂等：无效 token 忽略）。 */
    void logout(String accessToken, String refreshToken);

    /**
     * 统一组装 TokenResponseDTO；profile 为 null 时降级为仅含 userId/role 的 UserDTO
     * （资料 enrich 失败不阻断签发）。
     *
     * @param mustChangePassword      是否必须先改密：会同时写入双 token 的 JWT claim 与响应字段，
     *                                前端据此引导跳转，下游安全过滤器据此拦截业务请求。
     * @param mfaEnrollmentRequired   角色被策略要求启用 MFA 但尚未绑定：写入受限声明，
     *                                过滤器只放行绑定流程与账号自助端点。
     */
    TokenResponseDTO generateTokenResponse(Integer userId, String role, UserProfileDTO profile,
                                           boolean mustChangePassword, boolean mfaEnrollmentRequired);

    /** 兼容无需强制 MFA 的场景（注册等），等价于 mfaEnrollmentRequired=false。 */
    default TokenResponseDTO generateTokenResponse(Integer userId, String role, UserProfileDTO profile,
                                                   boolean mustChangePassword) {
        return generateTokenResponse(userId, role, profile, mustChangePassword, false);
    }

    /** 档案 → UserDTO 的统一映射（userId/username/nickname/avatar/role）。 */
    UserDTO toUserDTO(UserProfileDTO profile);
}
