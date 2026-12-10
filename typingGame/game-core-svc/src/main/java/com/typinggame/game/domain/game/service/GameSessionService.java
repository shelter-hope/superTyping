package com.typinggame.game.domain.game.service;

import com.typinggame.dto.game.GameSessionCreateDTO;
import com.typinggame.dto.game.GameSessionDTO;

/**
 * 对局会话用例：创建并登记运行中的会话。
 */
public interface GameSessionService {
    GameSessionDTO createSession(Integer userId, GameSessionCreateDTO request);
}
