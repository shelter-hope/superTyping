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
     */
    TokenResponseDTO generateTokenResponse(Integer userId, String role, UserProfileDTO profile);

    /** 档案 → UserDTO 的统一映射（userId/username/nickname/avatar/role）。 */
    UserDTO toUserDTO(UserProfileDTO profile);
}
