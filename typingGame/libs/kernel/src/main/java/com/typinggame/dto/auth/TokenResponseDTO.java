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
    private UserDTO user;
}
