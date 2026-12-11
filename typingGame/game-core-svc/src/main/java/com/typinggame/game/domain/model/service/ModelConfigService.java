package com.typinggame.game.domain.model.service;

import com.typinggame.enums.GameMode;

/**
 * 数学模型配置的统一读取门面：按「平台常量 → 模式参数 → 用户参数」解析生效值。
 *
 * <p>难度投影与对外生效配置视图都只经此读取，禁止各自拼接多个仓储；
 * 本门面只读、不写入，也不做缓存，保证多实例下与数据库实时一致。
 */
public interface ModelConfigService {

    /** 解析指定用户与模式的生效模型参数；userId 为空时只解析平台 + 模式层。 */
    ModelConfigSnapshot resolve(Integer userId, GameMode gameMode);
}
