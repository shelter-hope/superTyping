package com.typinggame.auth.service;

import com.typinggame.auth.dto.AppTicketExchangeDTO;
import com.typinggame.auth.dto.ExchangeTokenResponseDTO;
import com.typinggame.auth.dto.TicketResponseDTO;

/**
 * 一次性票据领域服务：WS 握手票据（chat-svc 消费）、远程应用票据与票据交换。
 * 票据 = Redis 一次性键（getAndDelete 保证单次消费），value 为 userId。
 */
public interface TicketService {

    /** 签发 IM WebSocket 握手票据：Redis key im:ticket:&lt;uuid&gt;，TTL 30s，chat-svc 原样消费。 */
    TicketResponseDTO issueWsTicket(Integer userId);

    /** 签发远程应用票据：Redis key auth:ticket:&lt;uuid&gt;，TTL 10 分钟。 */
    TicketResponseDTO issueAppTicket(Integer userId);

    /** 票据换受限 access token：aud=appId、scope 取白名单配置、TTL 10 分钟，票据单次消费。 */
    ExchangeTokenResponseDTO exchange(AppTicketExchangeDTO request);
}
