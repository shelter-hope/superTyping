package com.typinggame.game.domain.game.controller;

import com.typinggame.dto.game.EffectiveGameConfigDTO;
import com.typinggame.dto.game.GameCharTypeConfigDTO;
import com.typinggame.dto.game.GameCharTypeConfigUpdateDTO;
import com.typinggame.dto.game.GameRecommendDTO;
import com.typinggame.dto.game.GameSessionCreateDTO;
import com.typinggame.dto.game.GameSessionDTO;
import com.typinggame.dto.game.NextRoundResponseDTO;
import com.typinggame.game.domain.game.service.GameConfigService;
import com.typinggame.game.service.EffectiveConfigService;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 对局配置公开入口：userId 一律取自认证上下文，各用例透传参数并包装为 ResultMessage。
 */
class GameConfigControllerTest {

    private static final Integer SELF_ID = 7;

    private final GameConfigService gameConfigService = mock(GameConfigService.class);
    private final EffectiveConfigService effectiveConfigService = mock(EffectiveConfigService.class);
    private GameConfigController controller;

    @BeforeEach
    void setUp() {
        controller = new GameConfigController(gameConfigService, effectiveConfigService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(String.valueOf(SELF_ID), null, List.of()));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void effectiveConfigUsesAuthenticatedUser() {
        EffectiveGameConfigDTO dto = new EffectiveGameConfigDTO();
        when(effectiveConfigService.resolve(SELF_ID, "limit")).thenReturn(dto);

        ResultMessage<EffectiveGameConfigDTO> body = controller.getEffectiveConfig("limit").getBody();

        assertSame(dto, body.getData());
    }

    @Test
    void charTypesReadAndUpdateDelegate() {
        GameCharTypeConfigDTO dto = new GameCharTypeConfigDTO();
        when(gameConfigService.getCharTypes(SELF_ID, "endless")).thenReturn(dto);
        GameCharTypeConfigUpdateDTO request = new GameCharTypeConfigUpdateDTO();
        when(gameConfigService.updateCharTypes(SELF_ID, request)).thenReturn(true);

        assertSame(dto, controller.getCharTypes("endless").getBody().getData());
        assertEquals(true, controller.updateCharTypes(request).getBody().getData());
    }

    @Test
    void recommendAndNextRoundPassQueryParameters() {
        GameRecommendDTO recommend = new GameRecommendDTO();
        NextRoundResponseDTO nextRound = new NextRoundResponseDTO();
        when(gameConfigService.getRecommend(SELF_ID, "endless")).thenReturn(recommend);
        when(gameConfigService.getNextRound(SELF_ID, 3L, 2, "dictionary", List.of(5), null))
                .thenReturn(nextRound);

        assertSame(recommend, controller.getRecommend("endless").getBody().getData());
        assertSame(nextRound, controller.getNextRound(3L, 2, "dictionary", List.of(5), null)
                .getBody().getData());
    }

    @Test
    void createSessionDelegatesWithAuthenticatedUser() {
        GameSessionCreateDTO request = new GameSessionCreateDTO();
        GameSessionDTO dto = new GameSessionDTO();
        when(gameConfigService.createSession(SELF_ID, request)).thenReturn(dto);

        assertSame(dto, controller.createSession(request).getBody().getData());
        verify(gameConfigService).createSession(SELF_ID, request);
    }
}
