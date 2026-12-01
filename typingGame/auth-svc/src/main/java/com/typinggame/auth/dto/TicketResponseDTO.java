package com.typinggame.auth.dto;

import lombok.Data;

/**
 * 一次性票据签发响应（WS 握手票据 / 远程应用票据共用结构）。
 * WS 票据 expiresIn 为 null（与 chat-svc 旧端点 {ticket} 形状兼容，前端只读 ticket 字段）；
 * 应用票据 expiresIn 为剩余有效期秒数。
 */
@Data
public class TicketResponseDTO {

    /** 一次性票据（UUID）。 */
    private String ticket;

    /** 票据有效期（秒）；WS 握手票据无此语义，为 null。 */
    private Long expiresIn;
}
