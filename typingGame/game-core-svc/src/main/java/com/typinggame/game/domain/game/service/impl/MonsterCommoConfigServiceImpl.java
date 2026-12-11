package com.typinggame.game.domain.game.service.impl;

import com.typinggame.game.domain.game.entity.SystemMonsterCommoConfig;
import com.typinggame.game.domain.game.repository.SystemMonsterCommoConfigRepository;
import com.typinggame.game.domain.game.service.MonsterCommoConfigService;
import org.springframework.stereotype.Service;

/**
 * 怪物通用边界只读实现：全表通常仅一行配置，取首条即可。
 */
@Service
public class MonsterCommoConfigServiceImpl implements MonsterCommoConfigService {

    private final SystemMonsterCommoConfigRepository systemMonsterCommoConfigRepository;

    public MonsterCommoConfigServiceImpl(SystemMonsterCommoConfigRepository systemMonsterCommoConfigRepository) {
        this.systemMonsterCommoConfigRepository = systemMonsterCommoConfigRepository;
    }

    @Override
    public SystemMonsterCommoConfig getBounds() {
        return systemMonsterCommoConfigRepository.findAll().stream().findFirst().orElse(null);
    }
}
