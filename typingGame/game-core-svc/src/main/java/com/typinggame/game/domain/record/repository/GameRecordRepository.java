package com.typinggame.game.domain.record.repository;

import com.typinggame.game.domain.record.entity.GameRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

@Repository
public interface GameRecordRepository extends JpaRepository<GameRecord, Integer>, JpaSpecificationExecutor<GameRecord> {
    List<GameRecord> findByUserId(Integer userId, Pageable pageable);
    List<GameRecord> findByUserIdAndGameMode(Integer userId, String gameMode, Pageable pageable);

    List<GameRecord> findByUserIdAndCreateTimeBetween(Integer userId, Date startDate, Date endDate, Pageable pageable);
    List<GameRecord> findByUserIdAndCreateTimeAfter(Integer userId, Date startDate, Pageable pageable);
    List<GameRecord> findByUserIdAndCreateTimeBetween(Integer userId, Date startDate, Date endDate);

    Page<GameRecord> findByGameMode(String gameMode, Pageable pageable);

    Page<GameRecord> findAllByUserId(Integer userId, Pageable pageable);
    Page<GameRecord> findAllByUserIdAndGameMode(Integer userId, String gameMode, Pageable pageable);

    GameRecord findTopByUserIdAndGameModeOrderByTotalScoreDesc(Integer userId, String gameMode);

    /** 复盘对比用：本人同模式下除当前局之外的最近记录（分页限制由调用方给出）。 */
    List<GameRecord> findByUserIdAndGameModeAndRecordIdNot(Integer userId, String gameMode, Integer recordId,
                                                           Pageable pageable);

    /**
     * 同水平玩家聚合：同模式、排除本人、指定时间之后、准确率落在区间内的记录数与均值。
     * 返回单行 Object[]：[记录数, 平均得分, 平均速度, 平均准确率]。
     */
    @Query("SELECT COUNT(g), AVG(g.totalScore), AVG(g.avgSpeed), AVG(g.avgAccuracy) FROM GameRecord g "
            + "WHERE g.gameMode = :gameMode AND g.userId <> :userId AND g.createTime >= :since "
            + "AND g.avgAccuracy BETWEEN :minAccuracy AND :maxAccuracy")
    List<Object[]> aggregatePeerStats(@Param("gameMode") String gameMode,
                                      @Param("userId") Integer userId,
                                      @Param("since") Date since,
                                      @Param("minAccuracy") BigDecimal minAccuracy,
                                      @Param("maxAccuracy") BigDecimal maxAccuracy);

    void deleteByUserId(Integer userId);

    /** 保留期清理：统计早于截止时间的对局明细行数（试运行只统计不删除）。 */
    long countByCreateTimeBefore(Date cutoff);

    /** 保留期清理：删除早于截止时间的对局明细（汇总统计保留在 user_info/char_stats）。 */
    @Modifying
    @Query("delete from GameRecord r where r.createTime < :cutoff")
    int deleteByCreateTimeBefore(@Param("cutoff") Date cutoff);

    @Query("SELECT COUNT(DISTINCT g.userId) FROM GameRecord g WHERE g.createTime >= :since")
    long countDistinctUsersSince(@Param("since") Date since);
}