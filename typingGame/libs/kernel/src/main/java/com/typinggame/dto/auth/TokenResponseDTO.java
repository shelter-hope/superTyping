package com.typinggame.dto.auth;

import com.typinggame.dto.user.UserDTO;
import lombok.Data;

/**
 * 令牌响应DTO
 */
@Data
public class TokenResponseDTO {
    private String accessToken;
    private String refreshToken;
    private long expiresIn;
    private long refreshExpiresIn;
    private String tokenType;
    /**
     * 是否必须先修改密码（首次登录 / 仍在使用种子默认口令）。
     * 前端据此跳转设置页引导改密；后端已在 JWT 中写入同一标记并在过滤器强制拦截。
     */
    private Boolean mustChangePassword;
    /**
     * 是否需要完成双因素认证第二步：为 true 时本次响应不含 accessToken/user，
     * 只返回短期 mfaToken，前端凭它调用 {@code /auth/mfa/login} 换取正式令牌。
     */
    private Boolean mfaRequired;
    /** 密码校验通过后签发的一次性挑战令牌（有效期短、类型为 mfa_challenge，不能访问业务接口）。 */
    private String mfaToken;
    private UserDTO user;
}
