package com.typinggame.game.domain.game.repository;

import com.typinggame.game.domain.game.entity.MonsterParentRelation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MonsterParentRelationRepository extends JpaRepository<MonsterParentRelation, Long> {

    /** 账号注销：删除该用户全部怪物尝试相关的遗传关系（子代 ∈ 用户尝试）。 */
    @Modifying
    @Query("delete from MonsterParentRelation r where r.childAttemptId in "
            + "(select a.attemptId from MonsterAttempt a where a.sessionId in "
            + "(select s.sessionId from GameSession s where s.userId = :userId))")
    int deleteByUserAttempts(@Param("userId") Integer userId);

    /** 保留期清理：统计早于截止时间的会话相关的遗传关系。 */
    @Query("select count(r) from MonsterParentRelation r where r.childAttemptId in "
            + "(select a.attemptId from MonsterAttempt a where a.sessionId in "
            + "(select s.sessionId from GameSession s where s.startTime < :cutoff))")
    long countBySessionStartTimeBefore(@Param("cutoff") java.util.Date cutoff);

    /** 保留期清理：删除早于截止时间的会话相关的遗传关系（须先于尝试删除）。 */
    @Modifying
    @Query("delete from MonsterParentRelation r where r.childAttemptId in "
            + "(select a.attemptId from MonsterAttempt a where a.sessionId in "
            + "(select s.sessionId from GameSession s where s.startTime < :cutoff))")
    int deleteBySessionStartTimeBefore(@Param("cutoff") java.util.Date cutoff);
}
