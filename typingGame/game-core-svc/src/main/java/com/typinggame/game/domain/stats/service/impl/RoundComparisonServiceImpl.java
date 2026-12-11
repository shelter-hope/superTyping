package com.typinggame.game.domain.stats.service.impl;

import com.typinggame.common.exception.BusinessException;
import com.typinggame.dto.stats.RoundComparisonDTO;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.record.service.GameRecordQueryService;
import com.typinggame.game.domain.stats.service.RoundComparisonService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;

/**
 * 复盘对比实现：
 * - 历史：本人同模式、排除本局的最近记录（最多 500 局），在内存中求均值/最佳；
 * - 同水平：近 30 天、同模式、准确率相差不超过 5 个百分点的其他玩家记录，用单次聚合查询；
 * - 均不落库，每次按当前数据实时计算。
 */
@Service
public class RoundComparisonServiceImpl implements RoundComparisonService {

    private static final int HISTORY_LIMIT = 500;
    private static final int PEER_DAYS = 30;
    private static final BigDecimal PEER_ACCURACY_BAND = new BigDecimal("5");
    private static final BigDecimal ZERO = BigDecimal.ZERO;

    private final GameRecordQueryService gameRecordQueryService;

    public RoundComparisonServiceImpl(GameRecordQueryService gameRecordQueryService) {
        this.gameRecordQueryService = gameRecordQueryService;
    }

    @Override
    public RoundComparisonDTO getComparison(Integer userId, Integer recordId) {
        if (userId == null || recordId == null) {
            throw BusinessException.badRequest("对局记录ID不能为空");
        }
        GameRecord record = gameRecordQueryService.getRecord(recordId);
        if (!Objects.equals(record.getUserId(), userId)) {
            throw BusinessException.forbidden("只能查看本人的对局复盘");
        }

        List<GameRecord> history = gameRecordQueryService.findModeHistoryExcluding(
                userId, record.getGameMode(), recordId, HISTORY_LIMIT);

        RoundComparisonDTO.RoundComparisonDTOBuilder builder = RoundComparisonDTO.builder()
                .recordId(recordId)
                .gameMode(record.getGameMode())
                .currentScore(record.getTotalScore())
                .currentAvgSpeed(record.getAvgSpeed())
                .currentAvgAccuracy(record.getAvgAccuracy())
                .historyGames(history.size())
                .historyAvgScore(average(history, GameRecord::getTotalScore))
                .historyAvgSpeed(average(history, GameRecord::getAvgSpeed))
                .historyAvgAccuracy(average(history, GameRecord::getAvgAccuracy))
                .historyBestScore(history.stream().map(GameRecord::getTotalScore).filter(Objects::nonNull)
                        .max(Integer::compareTo).orElse(null))
                .historyBestSpeed(max(history, GameRecord::getAvgSpeed))
                .historyBestAccuracy(max(history, GameRecord::getAvgAccuracy));

        if (record.getAvgAccuracy() != null) {
            BigDecimal minAccuracy = record.getAvgAccuracy().subtract(PEER_ACCURACY_BAND).max(ZERO);
            BigDecimal maxAccuracy = record.getAvgAccuracy().add(PEER_ACCURACY_BAND).min(new BigDecimal("100"));
            Date since = new Date(System.currentTimeMillis() - PEER_DAYS * 24L * 60 * 60 * 1000);
            GameRecordQueryService.PeerStats peers = gameRecordQueryService.aggregatePeerStats(
                    record.getGameMode(), userId, since, minAccuracy, maxAccuracy);
            builder.peerGames(peers.games())
                    .peerAvgScore(peers.avgScore())
                    .peerAvgSpeed(peers.avgSpeed())
                    .peerAvgAccuracy(peers.avgAccuracy())
                    .peerAccuracyBand(PEER_ACCURACY_BAND);
        }

        return builder.build();
    }

    private static BigDecimal average(List<GameRecord> records, RecordValueGetter getter) {
        BigDecimal sum = BigDecimal.ZERO;
        int count = 0;
        for (GameRecord record : records) {
            BigDecimal value = toBigDecimal(getter.get(record));
            if (value != null) {
                sum = sum.add(value);
                count++;
            }
        }
        return count == 0 ? null : sum.divide(BigDecimal.valueOf(count), 1, RoundingMode.HALF_UP);
    }

    private static BigDecimal max(List<GameRecord> records, RecordValueGetter getter) {
        BigDecimal max = null;
        for (GameRecord record : records) {
            BigDecimal value = toBigDecimal(getter.get(record));
            if (value != null && (max == null || value.compareTo(max) > 0)) {
                max = value;
            }
        }
        return max;
    }

    private static BigDecimal toBigDecimal(Number value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        return BigDecimal.valueOf(value.doubleValue());
    }

    /** 让同一 average/max 方法同时接受整数得分与小数速度/准确率。 */
    @FunctionalInterface
    private interface RecordValueGetter {
        Number get(GameRecord record);
    }
}
