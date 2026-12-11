package com.typinggame.game.domain.game.service;

import java.math.BigDecimal;

/**
 * 已结算轮次的跨域只读门面：record 域结算对局时经此读取轮次最终难度，
 * 不直接依赖 game 域仓储。
 */
public interface GameRoundQueryService {

    /** 读取轮次结算后的难度；轮次不存在或未写入难度时返回 null。 */
    BigDecimal findDifficultyAfter(Long roundId);
}
