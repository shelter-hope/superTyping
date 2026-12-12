package com.typinggame.game.domain.record.service.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.game.domain.game.entity.StringParent;
import com.typinggame.game.domain.game.service.MonsterDataService;
import com.typinggame.game.domain.game.service.StringParentService;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.record.repository.GameRecordRepository;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import com.typinggame.game.domain.stats.service.CharacterStatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.util.Date;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 记录域管理服务：分页收敛（page≥1、size≤200）、修补保护主键/归属字段、级联清理顺序。
 */
class RecordAdminServiceTest {

    private final GameRecordRepository gameRecordRepository = mock(GameRecordRepository.class);
    private final MonsterDataService monsterDataService = mock(MonsterDataService.class);
    private final CharacterStatsService characterStatsService = mock(CharacterStatsService.class);
    private final StringParentService stringParentService = mock(StringParentService.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private RecordAdminService service;

    @BeforeEach
    void setUp() {
        service = new RecordAdminService(gameRecordRepository, monsterDataService, characterStatsService,
                stringParentService, objectMapper);
    }

    @Test
    void getGameRecordsClampsPaging() {
        Page<GameRecord> page = Page.empty();
        when(gameRecordRepository.findAll(any(Specification.class),
                org.mockito.ArgumentMatchers.eq(PageRequest.of(0, 200, Sort.by(Sort.Direction.DESC, "recordId")))))
                .thenReturn(page);

        Map<String, Object> result = service.getGameRecords(0, 500, 7, "endless");

        assertTrue(result.containsKey("records"));
    }

    @Test
    void updateGameRecordRejectsMissingRowAndNullUpdates() {
        when(gameRecordRepository.findById(1)).thenReturn(Optional.empty());

        assertFalse(service.updateGameRecord(1, Map.of("totalScore", 10)));
        assertFalse(service.updateGameRecord(2, null));
        verify(gameRecordRepository, never()).save(any());
    }

    @Test
    void updateGameRecordCopiesEditableFieldsOnly() {
        GameRecord record = new GameRecord();
        record.setRecordId(1);
        record.setUserId(7);
        record.setTotalScore(100);
        when(gameRecordRepository.findById(1)).thenReturn(Optional.of(record));

        assertTrue(service.updateGameRecord(1, Map.of("totalScore", 999, "userId", 999)));

        assertEquals(999, record.getTotalScore());
        // 主键与归属不允许经修补接口篡改
        assertEquals(1, record.getRecordId());
        assertEquals(7, record.getUserId());
        verify(gameRecordRepository).save(record);
    }

    @Test
    void deleteGameRecordOnlyDeletesExistingRow() {
        when(gameRecordRepository.existsById(1)).thenReturn(true);
        when(gameRecordRepository.existsById(2)).thenReturn(false);

        service.deleteGameRecord(1);
        service.deleteGameRecord(2);

        verify(monsterDataService).deleteByRecordId(1);
        verify(monsterDataService).deleteByRecordId(2);
        verify(gameRecordRepository).deleteById(1);
        verify(gameRecordRepository, never()).deleteById(2);
    }

    @Test
    void deleteUserGameDataCascadesAcrossDomains() {
        service.deleteUserGameData(7);

        verify(monsterDataService).deleteByUserId(7);
        verify(gameRecordRepository).deleteByUserId(7);
        verify(characterStatsService).deleteByUserId(7);
    }

    @Test
    void characterStatsAndStringParentsUseDefaultSort() {
        when(characterStatsService.findAll(any(Specification.class),
                org.mockito.ArgumentMatchers.eq(PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "statId")))))
                .thenReturn(Page.empty());
        when(stringParentService.findAll(any(Specification.class),
                org.mockito.ArgumentMatchers.eq(PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "id")))))
                .thenReturn(Page.empty());

        assertTrue(service.getCharacterStats(1, 20, 7, "lower", "a").containsKey("items"));
        assertTrue(service.getStringParents(1, 20, 7).containsKey("items"));
    }

    @Test
    void monsterDataPagesWithoutSort() {
        when(monsterDataService.findByRecordId(9, PageRequest.of(0, 100))).thenReturn(Page.empty());

        assertTrue(service.getMonsterData(9, 1, 100).containsKey("items"));
    }

    @Test
    void countsDelegate() {
        Date since = new Date(0);
        when(gameRecordRepository.count()).thenReturn(12L);
        when(gameRecordRepository.count(any(Specification.class))).thenReturn(5L);
        when(gameRecordRepository.countDistinctUsersSince(since)).thenReturn(3L);

        assertEquals(12L, service.countRecords());
        assertEquals(5L, service.countRecordsSince(since));
        assertEquals(3L, service.countDistinctUsersSince(since));
    }
}
