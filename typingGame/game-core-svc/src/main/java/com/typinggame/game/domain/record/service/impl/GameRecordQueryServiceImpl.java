package com.typinggame.game.domain.record.service.impl;

import com.typinggame.common.exception.BusinessException;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.record.repository.GameRecordRepository;
import com.typinggame.game.domain.record.service.GameRecordQueryService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Date;
import java.util.List;

/**
 * 对局记录跨域只读查询实现：只依赖 {@link GameRecordRepository}，不触碰写链路，避免 Bean 循环。
 */
@Service
public class GameRecordQueryServiceImpl implements GameRecordQueryService {

    private final GameRecordRepository gameRecordRepository;

    public GameRecordQueryServiceImpl(GameRecordRepository gameRecordRepository) {
        this.gameRecordRepository = gameRecordRepository;
    }

    @Override
    public List<GameRecord> findRecentByUser(Integer userId, int limit) {
        return gameRecordRepository.findByUserId(userId, PageRequest.of(0, limit));
    }

    @Override
    public List<GameRecord> findByUserAndCreateTimeBetween(Integer userId, Date start, Date end) {
        return gameRecordRepository.findByUserIdAndCreateTimeBetween(userId, start, end);
    }

    @Override
    public List<GameRecord> findRecentByUserAndCreateTimeBetween(Integer userId, Date start, Date end, int limit) {
        return gameRecordRepository.findByUserIdAndCreateTimeBetween(userId, start, end,
                PageRequest.of(0, Math.max(1, limit), Sort.by(Sort.Direction.DESC, "createTime")));
    }

    @Override
    public GameRecord getRecord(Integer recordId) {
        return gameRecordRepository.findById(recordId)
                .orElseThrow(() -> BusinessException.notFound("对局记录不存在"));
    }

    @Override
    public List<GameRecord> findModeHistoryExcluding(Integer userId, String gameMode, Integer excludedRecordId,
                                                     int limit) {
        return gameRecordRepository.findByUserIdAndGameModeAndRecordIdNot(userId, gameMode, excludedRecordId,
                PageRequest.of(0, Math.max(1, limit), Sort.by(Sort.Direction.DESC, "createTime")));
    }

    @Override
    public PeerStats aggregatePeerStats(String gameMode, Integer excludeUserId, Date since,
                                        BigDecimal minAccuracy, BigDecimal maxAccuracy) {
        List<Object[]> rows = gameRecordRepository.aggregatePeerStats(gameMode, excludeUserId, since,
                minAccuracy, maxAccuracy);
        if (rows.isEmpty() || rows.get(0) == null) {
            return new PeerStats(0, null, null, null);
        }
        Object[] row = rows.get(0);
        return new PeerStats(
                row[0] == null ? 0 : ((Number) row[0]).longValue(),
                toDecimal(row[1]),
                toDecimal(row[2]),
                toDecimal(row[3]));
    }

    private static BigDecimal toDecimal(Object value) {
        if (value instanceof BigDecimal decimal) {
            return decimal.setScale(1, RoundingMode.HALF_UP);
        }
        if (value instanceof Number number) {
            return BigDecimal.valueOf(number.doubleValue()).setScale(1, RoundingMode.HALF_UP);
        }
        return null;
    }
}
