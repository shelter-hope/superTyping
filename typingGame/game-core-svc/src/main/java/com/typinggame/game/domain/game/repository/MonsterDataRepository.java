package com.typinggame.game.domain.game.repository;

import com.typinggame.game.domain.game.entity.MonsterData;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 怪物数据访问。两处「按用户找候选父代 / 按用户清理」需要跨 record 表查询，
 * 用原生 SQL 保持 game 域不 import record 实体（域边界在类依赖层守住；表仍属本服务）。
 */
@Repository
public interface MonsterDataRepository extends JpaRepository<MonsterData, Integer> {

    List<MonsterData> findByRecordId(Integer recordId);

    Page<MonsterData> findByRecordId(Integer recordId, Pageable pageable);

    List<MonsterData> findByMonsterIdIn(List<Integer> monsterIds);

    @Query(value = "SELECT m.* FROM monster_data m JOIN game_record r ON m.record_id = r.record_id "
            + "WHERE r.user_id = :userId ORDER BY m.score DESC, m.survival_time DESC", nativeQuery = true)
    List<MonsterData> findCandidateParentsByUserId(Integer userId, Pageable pageable);

    void deleteByRecordId(Integer recordId);

    @Modifying
    @Query(value = "DELETE m FROM monster_data m JOIN game_record r ON m.record_id = r.record_id "
            + "WHERE r.user_id = :userId", nativeQuery = true)
    void deleteByUserId(Integer userId);
}
