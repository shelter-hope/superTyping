package com.typinggame.game.domain.game.service.impl;

import com.typinggame.dto.game.GameSessionCreateDTO;
import com.typinggame.dto.game.GameSessionDTO;
import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.entity.GameSession;
import com.typinggame.game.domain.game.repository.GameSessionRepository;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 会话登记：模式映射、初始状态与 DTO 返回字段必须稳定，供前端准备页/对局页使用。
 */
class GameSessionServiceImplTest {

    private final GameSessionRepository repository = mock(GameSessionRepository.class);
    private final GameSessionServiceImpl service = new GameSessionServiceImpl(repository);

    @Test
    void createSessionFillsRunningStateAndMapsClientMode() {
        when(repository.save(any(GameSession.class))).thenAnswer(invocation -> {
            GameSession saved = invocation.getArgument(0);
            saved.setSessionId(99L);
            return saved;
        });
        GameSessionCreateDTO request = new GameSessionCreateDTO();
        request.setGameMode(GameMode.LIMIT_TIME.toClientMode());

        GameSessionDTO dto = service.createSession(7, request);

        assertEquals(99L, dto.getSessionId());
        assertEquals(GameMode.LIMIT_TIME.toClientMode(), dto.getGameMode());
        assertEquals("RUNNING", dto.getStatus());
        assertEquals(1, dto.getCurrentRound());
    }

    @Test
    void nullRequestFallsBackToDefaultMode() {
        when(repository.save(any(GameSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        GameSessionDTO dto = service.createSession(7, null);

        assertEquals(GameMode.fromClientMode(null).toClientMode(), dto.getGameMode());
        assertEquals("RUNNING", dto.getStatus());
    }
}
