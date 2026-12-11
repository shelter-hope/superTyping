package com.typinggame.game.domain.record.service;

import com.typinggame.game.domain.record.entity.GameRecord;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

/**
 * 对局记录的跨域只读查询入口（供 stats 域使用）。
 *
 * <p>为什么不直接复用 {@link GameRecordService}：record 写入链路依赖 stats 的字符/混淆服务，
 * 若 stats 再反向依赖 record 写服务会形成 Bean 循环；本接口只读、只依赖 Repository，
 * 用来打断循环并隔离 stats 域对 record 仓储的直接访问。
 */
public interface GameRecordQueryService {

    /** 按时间倒序取最近 N 局。 */
    List<GameRecord> findRecentByUser(Integer userId, int limit);

    /** 指定时间窗口内的全部记录。 */
    List<GameRecord> findByUserAndCreateTimeBetween(Integer userId, Date start, Date end);

    /** 指定时间窗口内按创建时间倒序取最近 N 局。 */
    List<GameRecord> findRecentByUserAndCreateTimeBetween(Integer userId, Date start, Date end, int limit);

    /** 取单局，不存在时抛 404 业务异常。 */
    GameRecord getRecord(Integer recordId);

    /** 同模式历史记录，按创建时间倒序、排除指定记录；最多 limit 局。 */
    List<GameRecord> findModeHistoryExcluding(Integer userId, String gameMode, Integer excludedRecordId, int limit);

    /** 同水平玩家聚合（近 since 之后、同模式、准确率区间内、排除本人）。 */
    PeerStats aggregatePeerStats(String gameMode, Integer excludeUserId, Date since,
                                 BigDecimal minAccuracy, BigDecimal maxAccuracy);

    /** 同水平聚合结果，避免把 Repository 的 Object[] 泄露到 stats 域。 */
    record PeerStats(long games, BigDecimal avgScore, BigDecimal avgSpeed, BigDecimal avgAccuracy) {
    }
}
