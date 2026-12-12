package com.typinggame.chat.controller;

import com.typinggame.chat.service.application.StickerService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 表情包 API：全部操作以认证用户身份下传服务层。
 */
class StickerControllerTest {

    private StickerService stickerService;
    private StickerController controller;

    @BeforeEach
    void setUp() {
        stickerService = mock(StickerService.class);
        controller = new StickerController(stickerService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("7", null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listAddRemoveAndReorderDelegate() {
        controller.listMy();
        verify(stickerService).listMy(7);

        controller.add(3);
        verify(stickerService).add(7, 3);

        when(stickerService.remove(7, 4)).thenReturn(true);
        assertTrue(controller.remove(4).getBody().getData());
        verify(stickerService).remove(7, 4);

        controller.reorder(List.of(3, 5));
        verify(stickerService).reorder(7, List.of(3, 5));
    }
}
