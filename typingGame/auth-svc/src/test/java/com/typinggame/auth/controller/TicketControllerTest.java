package com.typinggame.auth.controller;

import com.typinggame.auth.dto.AppTicketExchangeDTO;
import com.typinggame.auth.dto.ExchangeTokenResponseDTO;
import com.typinggame.auth.dto.TicketResponseDTO;
import com.typinggame.auth.service.TicketService;
import com.typinggame.common.exception.BusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 票据 API：登录态签发 WS/应用票据，exchange 匿名可调用，未登录签发必须 401。
 */
class TicketControllerTest {

    private TicketService ticketService;
    private TicketController controller;

    @BeforeEach
    void setUp() {
        ticketService = mock(TicketService.class);
        controller = new TicketController(ticketService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void issueEndpointsUseAuthenticatedUser() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("7", null, List.of()));
        TicketResponseDTO ws = new TicketResponseDTO();
        TicketResponseDTO app = new TicketResponseDTO();
        when(ticketService.issueWsTicket(7)).thenReturn(ws);
        when(ticketService.issueAppTicket(7)).thenReturn(app);

        assertSame(ws, controller.issueWsTicket().getBody().getData());
        assertSame(app, controller.issueAppTicket().getBody().getData());
    }

    @Test
    void issueRequiresAuthentication() {
        assertEquals(401, assertThrows(BusinessException.class, () -> controller.issueWsTicket()).getCode());
        assertEquals(401, assertThrows(BusinessException.class, () -> controller.issueAppTicket()).getCode());
    }

    @Test
    void exchangeDelegatesAnonymously() {
        AppTicketExchangeDTO request = new AppTicketExchangeDTO();
        ExchangeTokenResponseDTO response = new ExchangeTokenResponseDTO();
        when(ticketService.exchange(request)).thenReturn(response);

        assertSame(response, controller.exchange(request).getBody().getData());
        verify(ticketService).exchange(request);
    }
}
