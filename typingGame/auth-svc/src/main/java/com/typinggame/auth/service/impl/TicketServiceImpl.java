package com.typinggame.auth.service.impl;

import com.typinggame.auth.config.TicketClientProperties;
import com.typinggame.auth.dto.AppTicketExchangeDTO;
import com.typinggame.auth.dto.ExchangeTokenResponseDTO;
import com.typinggame.auth.dto.TicketResponseDTO;
import com.typinggame.auth.service.TicketService;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.common.security.JwtTokenProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * 一次性票据领域服务实现（Redis 一次性键，GET+DEL 脚本保证单次消费）：
 *  - WS 握手票据：im:ticket:&lt;uuid&gt;，TTL 30s，由 chat-svc WsTicketService.consume 原样消费（键格式不变）。
 *  - 应用票据：auth:ticket:&lt;uuid&gt;，TTL 10 分钟，仅本服务 exchange 消费。
 * 线程安全：无共享可变状态。
 */
@Service
public class TicketServiceImpl implements TicketService {

    private static final String WS_TICKET_KEY_PREFIX = "im:ticket:";
    private static final String APP_TICKET_KEY_PREFIX = "auth:ticket:";
    private static final Duration WS_TICKET_TTL = Duration.ofSeconds(30);
    private static final long APP_TICKET_TTL_SECONDS = 600;

    /**
     * 单次消费脚本：GET 与 DEL 在同一脚本内原子执行。
     * 不用 opsForValue().getAndDelete()：它下发 GETDEL，而 GETDEL 需要 Redis 6.2+，
     * 存量 Redis 5.x 会直接报 unknown command，导致票据永远兑换失败。
     */
    private static final RedisScript<String> CONSUME_SCRIPT = new DefaultRedisScript<>(
            "local v = redis.call('GET', KEYS[1]); if v then redis.call('DEL', KEYS[1]) end; return v",
            String.class);

    private final StringRedisTemplate redisTemplate;
    private final JwtTokenProvider jwtTokenProvider;
    private final TicketClientProperties ticketClientProperties;

    public TicketServiceImpl(StringRedisTemplate redisTemplate,
                             JwtTokenProvider jwtTokenProvider,
                             TicketClientProperties ticketClientProperties) {
        this.redisTemplate = redisTemplate;
        this.jwtTokenProvider = jwtTokenProvider;
        this.ticketClientProperties = ticketClientProperties;
    }

    @Override
    public TicketResponseDTO issueWsTicket(Integer userId) {
        String ticket = UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(WS_TICKET_KEY_PREFIX + ticket, String.valueOf(userId), WS_TICKET_TTL);
        TicketResponseDTO response = new TicketResponseDTO();
        response.setTicket(ticket);
        // expiresIn 保持 null：与 chat-svc 旧签发端点 {ticket} 形状兼容，前端只读 ticket
        return response;
    }

    @Override
    public TicketResponseDTO issueAppTicket(Integer userId) {
        String ticket = UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(APP_TICKET_KEY_PREFIX + ticket, String.valueOf(userId),
                Duration.ofSeconds(APP_TICKET_TTL_SECONDS));
        TicketResponseDTO response = new TicketResponseDTO();
        response.setTicket(ticket);
        response.setExpiresIn(APP_TICKET_TTL_SECONDS);
        return response;
    }

    @Override
    public ExchangeTokenResponseDTO exchange(AppTicketExchangeDTO request) {
        // 白名单前置校验：未知 appId 在消费票据前拒绝，避免无效请求耗掉一次性票据
        TicketClientProperties.ClientSpec spec = ticketClientProperties.getClients().get(request.getAppId());
        if (spec == null) {
            throw BusinessException.badRequest("未登记的接入应用：" + request.getAppId());
        }

        // GET+DEL 原子脚本：票据天然单次消费，重放/并发第二次必失败
        String userIdValue = redisTemplate.execute(CONSUME_SCRIPT, List.of(APP_TICKET_KEY_PREFIX + request.getTicket()));
        if (userIdValue == null) {
            throw BusinessException.unauthorized("票据无效或已过期");
        }
        Integer userId = Integer.valueOf(userIdValue);

        // 受限令牌：aud 锁定接入应用、scope 取白名单配置、TTL 10 分钟；不签发 refresh token
        String accessToken = jwtTokenProvider.generateToken(userId, "user",
                APP_TICKET_TTL_SECONDS * 1000, request.getAppId(), spec.getScopes());

        ExchangeTokenResponseDTO response = new ExchangeTokenResponseDTO();
        response.setAccessToken(accessToken);
        response.setExpiresIn(APP_TICKET_TTL_SECONDS);
        response.setAppId(request.getAppId());
        response.setScope(String.join(" ", spec.getScopes()));
        return response;
    }
}
