package com.typinggame.chat.support.im;

import com.typinggame.common.security.JwtTokenProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

/**
 * 浏览器 WebSocket 无法自定义 Authorization 头。
 * 握手优先消费 ?ticket= 一次性票据（WsTicketService 签发，30 秒有效、单次使用），
 * 避免长效 JWT 进入网关/代理访问日志；保留 ?token= 直连作为兼容回退。
 */
@Component
public class ImHandshakeInterceptor implements HandshakeInterceptor {

    public static final String USER_ID_ATTR = "imUserId";

    private final JwtTokenProvider jwtTokenProvider;
    private final WsTicketService wsTicketService;

    public ImHandshakeInterceptor(JwtTokenProvider jwtTokenProvider, WsTicketService wsTicketService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.wsTicketService = wsTicketService;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        var params = UriComponentsBuilder.fromUri(request.getURI()).build().getQueryParams();
        String ticket = params.getFirst("ticket");
        if (StringUtils.hasText(ticket)) {
            Integer userId = wsTicketService.consume(ticket);
            if (userId == null) {
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return false;
            }
            attributes.put(USER_ID_ATTR, userId);
            return true;
        }
        String token = params.getFirst("token");
        if (!StringUtils.hasText(token) || !jwtTokenProvider.validateToken(token)) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        // ?token= 回退绕过 Servlet 过滤器，必须在此处同样执行强制改密拦截，
        // 否则默认口令账号可直接建立 IM 连接
        if (jwtTokenProvider.isPasswordChangeRequired(token)) {
            response.setStatusCode(HttpStatus.FORBIDDEN);
            return false;
        }
        attributes.put(USER_ID_ATTR, jwtTokenProvider.getUserIdFromToken(token));
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
    }
}
