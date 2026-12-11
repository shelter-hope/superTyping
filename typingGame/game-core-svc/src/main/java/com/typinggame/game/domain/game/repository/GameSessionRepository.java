package com.typinggame.game.domain.game.repository;

import com.typinggame.game.domain.game.entity.GameSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface GameSessionRepository extends JpaRepository<GameSession, Long> {
    Optional<GameSession> findBySessionIdAndUserId(Long sessionId, Integer userId);

    /** 账号注销：删除该用户全部对局会话。 */
    void deleteByUserId(Integer userId);

    /** 保留期清理：早于截止时间开始的会话数。 */
    long countByStartTimeBefore(java.util.Date cutoff);

    /** 保留期清理：删除早于截止时间的会话（轮次/尝试由调用方先行清理）。 */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from GameSession s where s.startTime < :cutoff")
    int deleteByStartTimeBefore(@org.springframework.data.repository.query.Param("cutoff") java.util.Date cutoff);
}
