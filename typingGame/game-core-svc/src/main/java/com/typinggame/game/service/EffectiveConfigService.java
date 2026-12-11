package com.typinggame.game.service;

import com.typinggame.dto.game.EffectiveGameConfigDTO;

/**
 * 游戏运行态生效配置的统一读取门面。
 *
 * <p>跨 game/model 域聚合「平台默认 → 模式 → 用户」三层配置，只读、不写库、不缓存；
 * 外部排查与后续前端统一读取都走这里，避免各调用方自行拼接仓储。
 */
public interface EffectiveConfigService {

    /** 解析指定用户在指定模式的生效配置；userId 必须来自认证上下文，不接受客户端传入。 */
    EffectiveGameConfigDTO resolve(Integer userId, String gameMode);
}
