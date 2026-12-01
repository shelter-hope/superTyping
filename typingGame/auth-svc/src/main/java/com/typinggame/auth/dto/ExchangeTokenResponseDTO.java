package com.typinggame.auth.dto;

import lombok.Data;

/**
 * 票据交换响应：aud 受限 + scope 收缩的短期 access token（默认 10 分钟）。
 * 刻意不返回 refresh token 与用户资料——远程应用拿不到长期凭证，续期须回工作台。
 */
@Data
public class ExchangeTokenResponseDTO {

    private String accessToken;

    private String tokenType = "Bearer";

    /** access token 有效期（秒）。 */
    private long expiresIn;

    /** 接入应用标识（token 的 aud claim）。 */
    private String appId;

    /** 空格分隔的授权范围（token 的 scope claim）。 */
    private String scope;
}
