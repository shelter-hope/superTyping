package com.typinggame.game.domain.game.repository;

import com.typinggame.game.domain.game.entity.MonsterAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MonsterAttemptRepository extends JpaRepository<MonsterAttempt, Long> {
    List<MonsterAttempt> findByRoundId(Long roundId);
    List<MonsterAttempt> findBySessionIdAndResultOrderByFitnessDesc(Long sessionId, String result);

    /** 账号注销：按会话归属批量删除怪物尝试记录。 */
    @Modifying
    @Query("delete from MonsterAttempt a where a.sessionId in "
            + "(select s.sessionId from GameSession s where s.userId = :userId)")
    int deleteByUserSessions(@Param("userId") Integer userId);

    /** 保留期清理：统计早于截止时间的会话下怪物尝试数。 */
    @Query("select count(a) from MonsterAttempt a where a.sessionId in "
            + "(select s.sessionId from GameSession s where s.startTime < :cutoff)")
    long countBySessionStartTimeBefore(@Param("cutoff") java.util.Date cutoff);

    /** 保留期清理：删除早于截止时间的会话下怪物尝试。 */
    @Modifying
    @Query("delete from MonsterAttempt a where a.sessionId in "
            + "(select s.sessionId from GameSession s where s.startTime < :cutoff)")
    int deleteBySessionStartTimeBefore(@Param("cutoff") java.util.Date cutoff);
}
