package com.typinggame.game.domain.game.service;

import com.typinggame.game.domain.game.entity.MonsterData;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;

/**
 * 怪物数据的跨域门面：record 域落库对局怪物、管理端清理与分页查询都经此接口，
 * 不直接依赖 game 域仓储。
 */
public interface MonsterDataService {

    List<MonsterData> saveAll(List<MonsterData> monsters);

    Page<MonsterData> findByRecordId(Integer recordId, Pageable pageable);

    void deleteByRecordId(Integer recordId);

    void deleteByUserId(Integer userId);
}
