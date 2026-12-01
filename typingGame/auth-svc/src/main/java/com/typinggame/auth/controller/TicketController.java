package com.typinggame.auth.controller;

import com.typinggame.auth.dto.AppTicketExchangeDTO;
import com.typinggame.auth.dto.ExchangeTokenResponseDTO;
import com.typinggame.auth.dto.TicketResponseDTO;
import com.typinggame.auth.service.TicketService;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * 一次性票据 API（Phase 2.2 WS 票据迁入 + Phase 2.4 应用票据交换）：
 *  - POST /ws 与 POST /：需 Bearer token（userId 取认证上下文）；
 *  - POST /exchange：放行匿名（ticket 本身即凭证），appId 须在 auth.ticket.clients 白名单。
 */
@RestController
@RequestMapping("/api/v1/auth/tickets")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    /** IM WebSocket 握手票据（chat-svc /ws/im?ticket= 消费），30 秒一次性。 */
    @PostMapping("/ws")
    public ResponseEntity<ResultMessage<TicketResponseDTO>> issueWsTicket() {
        TicketResponseDTO response = ticketService.issueWsTicket(currentUserId());
        return ResponseEntity.ok(ResultMessage.success(response));
    }

    /** 远程应用票据：工作台向远程应用下发，10 分钟一次性，凭此换受限 access token。 */
    @PostMapping
    public ResponseEntity<ResultMessage<TicketResponseDTO>> issueAppTicket() {
        TicketResponseDTO response = ticketService.issueAppTicket(currentUserId());
        return ResponseEntity.ok(ResultMessage.success(response));
    }

    /** 票据交换：aud=appId、scope 受限、TTL 10 分钟的短期 token；票据单次消费，重放 401。 */
    @PostMapping("/exchange")
    public ResponseEntity<ResultMessage<ExchangeTokenResponseDTO>> exchange(@Valid @RequestBody AppTicketExchangeDTO request) {
        ExchangeTokenResponseDTO response = ticketService.exchange(request);
        return ResponseEntity.ok(ResultMessage.success(response));
    }

    /** 匿名可达的 exchange 不经过认证上下文；/ws 与 / 必须 login 态。 */
    private Integer currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw BusinessException.unauthorized("未登录");
        }
        return Integer.parseInt(authentication.getName());
    }
}
