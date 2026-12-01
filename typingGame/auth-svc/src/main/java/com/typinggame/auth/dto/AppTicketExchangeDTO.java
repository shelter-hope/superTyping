package com.typinggame.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 票据交换请求（/api/v1/auth/tickets/exchange，远程应用凭一次性票据换取受限 access token）。
 * ticket 本身即凭证，故该端点在 SecurityConfig 放行匿名访问。
 */
@Data
public class AppTicketExchangeDTO {

    /** POST /api/v1/auth/tickets 签发的一次性应用票据（auth:ticket:* 前缀）。 */
    @NotBlank(message = "票据不能为空")
    private String ticket;

    /** 接入应用标识，须在 auth.ticket.clients 白名单内。 */
    @NotBlank(message = "应用标识不能为空")
    private String appId;
}
