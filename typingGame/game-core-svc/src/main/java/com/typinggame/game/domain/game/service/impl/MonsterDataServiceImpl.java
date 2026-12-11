package com.typinggame.game.domain.game.service.impl;

import com.typinggame.game.domain.game.entity.MonsterData;
import com.typinggame.game.domain.game.repository.MonsterDataRepository;
import com.typinggame.game.domain.game.service.MonsterDataService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 怪物数据门面实现：直接委托本域仓储，不承载业务判断。
 */
@Service
public class MonsterDataServiceImpl implements MonsterDataService {

    private final MonsterDataRepository monsterDataRepository;

    public MonsterDataServiceImpl(MonsterDataRepository monsterDataRepository) {
        this.monsterDataRepository = monsterDataRepository;
    }

    @Override
    public List<MonsterData> saveAll(List<MonsterData> monsters) {
        return monsterDataRepository.saveAll(monsters);
    }

    @Override
    public Page<MonsterData> findByRecordId(Integer recordId, Pageable pageable) {
        return monsterDataRepository.findByRecordId(recordId, pageable);
    }

    @Override
    public void deleteByRecordId(Integer recordId) {
        monsterDataRepository.deleteByRecordId(recordId);
    }

    @Override
    public void deleteByUserId(Integer userId) {
        monsterDataRepository.deleteByUserId(userId);
    }
}
