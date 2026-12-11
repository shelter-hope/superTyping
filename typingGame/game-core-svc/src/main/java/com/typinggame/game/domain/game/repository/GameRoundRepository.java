package com.typinggame.game.domain.game.repository;

import com.typinggame.game.domain.game.entity.GameRound;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface GameRoundRepository extends JpaRepository<GameRound, Long> {
    Optional<GameRound> findBySessionIdAndRoundNum(Long sessionId, Integer roundNum);

    /** 账号注销：按会话归属批量删除轮次（保留会话表自身由 GameSessionRepository 处理）。 */
    @Modifying
    @Query("delete from GameRound r where r.sessionId in "
            + "(select s.sessionId from GameSession s where s.userId = :userId)")
    int deleteByUserSessions(@Param("userId") Integer userId);

    /** 保留期清理：统计早于截止时间的会话下轮次数。 */
    @Query("select count(r) from GameRound r where r.sessionId in "
            + "(select s.sessionId from GameSession s where s.startTime < :cutoff)")
    long countBySessionStartTimeBefore(@Param("cutoff") java.util.Date cutoff);

    /** 保留期清理：删除早于截止时间的会话下轮次。 */
    @Modifying
    @Query("delete from GameRound r where r.sessionId in "
            + "(select s.sessionId from GameSession s where s.startTime < :cutoff)")
    int deleteBySessionStartTimeBefore(@Param("cutoff") java.util.Date cutoff);
}
