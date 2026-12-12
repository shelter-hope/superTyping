package com.typinggame.chat.support.im;

import com.typinggame.common.security.JwtTokenProvider;
import com.typinggame.common.security.TokenRevocationService;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

/**
 * IM WebSocket 一次性握手票据：由 /api/v1/messages/ws-ticket 凭有效 access token 签发，
 * Redis 存储 30 秒 TTL，握手成功后票据即失效。
 */
@Service
public class WsTicketService {
    private static final Duration TTL = Duration.ofSeconds(30);

    /**
     * 单次消费脚本：GET 与 DEL 在同一脚本内原子执行。
     * 不用 opsForValue().getAndDelete()：它下发 GETDEL，而 GETDEL 需要 Redis 6.2+，
     * 存量 Redis 5.x 会直接报 unknown command 导致握手失败。
     */
    private static final RedisScript<String> CONSUME_SCRIPT = new DefaultRedisScript<>(
            "local v = redis.call('GET', KEYS[1]); if v then redis.call('DEL', KEYS[1]) end; return v",
            String.class);

    private final StringRedisTemplate redisTemplate;
    private final JwtTokenProvider jwtTokenProvider;
    private final TokenRevocationService tokenRevocationService;

    public WsTicketService(StringRedisTemplate redisTemplate, JwtTokenProvider jwtTokenProvider, TokenRevocationService tokenRevocationService) {
        this.redisTemplate = redisTemplate;
        this.jwtTokenProvider = jwtTokenProvider;
        this.tokenRevocationService = tokenRevocationService;
    }

    public String issue(String accessToken, Integer userId) {
        if (!"access".equals(jwtTokenProvider.getTokenType(accessToken)) || tokenRevocationService.isRevoked(accessToken)) {
            throw new IllegalArgumentException("连接票据需要有效的访问令牌");
        }
        String ticket = UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(key(ticket), String.valueOf(userId), TTL);
        return ticket;
    }

    public Integer consume(String ticket) {
        if (ticket == null || ticket.isBlank() || ticket.contains(".")) {
            return null;
        }
        String value = redisTemplate.execute(CONSUME_SCRIPT, List.of(key(ticket)));
        if (value == null) return null;
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static String key(String ticket) {
        return "im:ticket:" + ticket;
    }
}
