package com.typinggame.game.domain.record.service.impl;

import com.typinggame.common.exception.BusinessException;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.record.repository.GameRecordRepository;
import com.typinggame.game.domain.record.service.GameRecordQueryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 对局跨域只读查询：分页默认值收敛、单局 404 语义与同水平聚合的数值归一。
 */
class GameRecordQueryServiceImplTest {

    private final GameRecordRepository repository = mock(GameRecordRepository.class);
    private GameRecordQueryServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new GameRecordQueryServiceImpl(repository);
    }

    @Test
    void findRecentByUserPassesPageRequest() {
        GameRecord record = new GameRecord();
        when(repository.findByUserId(7, PageRequest.of(0, 10))).thenReturn(List.of(record));

        assertEquals(List.of(record), service.findRecentByUser(7, 10));
    }

    @Test
    void findByUserAndCreateTimeBetweenDelegates() {
        Date start = new Date(0);
        Date end = new Date(1000);
        when(repository.findByUserIdAndCreateTimeBetween(7, start, end)).thenReturn(List.of());

        assertEquals(List.of(), service.findByUserAndCreateTimeBetween(7, start, end));
    }

    @Test
    void recentWindowSortsByCreateTimeDescAndKeepsAtLeastOne() {
        Date start = new Date(0);
        Date end = new Date(1000);
        PageRequest page = PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, "createTime"));
        when(repository.findByUserIdAndCreateTimeBetween(7, start, end, page)).thenReturn(List.of());

        service.findRecentByUserAndCreateTimeBetween(7, start, end, 0);

        verify(repository).findByUserIdAndCreateTimeBetween(7, start, end, page);
    }

    @Test
    void getRecordReturnsRowOrThrowsNotFound() {
        GameRecord record = new GameRecord();
        when(repository.findById(9)).thenReturn(Optional.of(record));
        assertSame(record, service.getRecord(9));

        when(repository.findById(10)).thenReturn(Optional.empty());
        assertThrows(BusinessException.class, () -> service.getRecord(10));
    }

    @Test
    void modeHistoryExcludesCurrentRecord() {
        PageRequest page = PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "createTime"));
        when(repository.findByUserIdAndGameModeAndRecordIdNot(7, "endless", 9, page)).thenReturn(List.of());

        service.findModeHistoryExcluding(7, "endless", 9, 10);

        verify(repository).findByUserIdAndGameModeAndRecordIdNot(7, "endless", 9, page);
    }

    @Test
    void aggregatePeerStatsReturnsZerosWhenNoRows() {
        Date since = new Date(0);
        when(repository.aggregatePeerStats("endless", 7, since, BigDecimal.ZERO, BigDecimal.ONE))
                .thenReturn(List.of());

        GameRecordQueryService.PeerStats stats = service.aggregatePeerStats(
                "endless", 7, since, BigDecimal.ZERO, BigDecimal.ONE);

        assertEquals(0, stats.games());
        assertNull(stats.avgScore());
        assertNull(stats.avgSpeed());
        assertNull(stats.avgAccuracy());
    }

    @Test
    void aggregatePeerStatsToleratesNullRow() {
        Date since = new Date(0);
        List<Object[]> rows = new ArrayList<>();
        rows.add(null);
        when(repository.aggregatePeerStats("endless", 7, since, BigDecimal.ZERO, BigDecimal.ONE))
                .thenReturn(rows);

        assertEquals(0, service.aggregatePeerStats("endless", 7, since, BigDecimal.ZERO, BigDecimal.ONE).games());
    }

    @Test
    void aggregatePeerStatsNormalizesNumbersToOneDecimal() {
        Date since = new Date(0);
        Object[] row = {12L, new BigDecimal("88.44"), 90.0d, null};
        // 单行结果必须用 singletonList，List.of(row) 会把 Object[] 拆成元素列表
        when(repository.aggregatePeerStats("endless", 7, since, BigDecimal.ZERO, BigDecimal.ONE))
                .thenReturn(java.util.Collections.singletonList(row));

        GameRecordQueryService.PeerStats stats = service.aggregatePeerStats(
                "endless", 7, since, BigDecimal.ZERO, BigDecimal.ONE);

        assertEquals(12, stats.games());
        // 展示口径固定 1 位小数：88.44 → 88.4，90 → 90.0
        assertEquals(new BigDecimal("88.4"), stats.avgScore());
        assertEquals(new BigDecimal("90.0"), stats.avgSpeed());
        assertNull(stats.avgAccuracy());
    }
}
