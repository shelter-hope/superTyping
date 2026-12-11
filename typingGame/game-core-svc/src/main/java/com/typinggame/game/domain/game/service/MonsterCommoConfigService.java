package com.typinggame.game.domain.game.service;

import com.typinggame.game.domain.game.entity.SystemMonsterCommoConfig;

/**
 * 怪物通用边界配置的跨域只读门面：model 域做难度投影时经此读取速度/长度上下限，
 * 不直接依赖 game 域仓储。
 */
public interface MonsterCommoConfigService {

    /** 读取全局怪物通用边界；无配置时返回 null，由调用方回落默认值。 */
    SystemMonsterCommoConfig getBounds();
}
