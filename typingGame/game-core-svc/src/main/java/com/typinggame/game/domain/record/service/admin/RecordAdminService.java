package com.typinggame.game.domain.record.service.admin;

import com.fasterxml.jackson.databind.ObjectMapper;

import com.typinggame.common.admin.AdminFilter;
import com.typinggame.common.admin.AdminPageSupport;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.game.entity.StringParent;
import com.typinggame.game.domain.stats.entity.CharacterStats;
import com.typinggame.game.domain.stats.repository.CharacterStatsRepository;
import com.typinggame.game.domain.record.repository.GameRecordRepository;
import com.typinggame.game.domain.game.repository.MonsterDataRepository;
import com.typinggame.game.domain.game.repository.StringParentRepository;
import com.typinggame.game.service.admin.PartialUpdate;
import jakarta.transaction.Transactional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.Map;

/** 管理端对局记录 / 字符统计 / 怪物数据查询与修补。 */
@Service
public class RecordAdminService {
    private final GameRecordRepository gameRecordRepository;
    private final MonsterDataRepository monsterDataRepository;
    private final CharacterStatsRepository characterStatsRepository;
    private final StringParentRepository stringParentRepository;
    private final ObjectMapper objectMapper;

    public RecordAdminService(GameRecordRepository gameRecordRepository,
                              MonsterDataRepository monsterDataRepository,
                              CharacterStatsRepository characterStatsRepository,
                              StringParentRepository stringParentRepository,
                              ObjectMapper objectMapper) {
        this.gameRecordRepository = gameRecordRepository;
        this.monsterDataRepository = monsterDataRepository;
        this.characterStatsRepository = characterStatsRepository;
        this.stringParentRepository = stringParentRepository;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> getGameRecords(int page, int pageSize, Integer userId, String gameMode) {
        AdminFilter<GameRecord> f = AdminFilter.of(GameRecord.class).eq("userId", userId).eq("gameMode", gameMode);
        return AdminPageSupport.pageMap("records", gameRecordRepository.findAll(f, pageable(page, pageSize, "recordId")));
    }

    @Transactional
    public boolean updateGameRecord(Integer recordId, Map<String, Object> updates) {
        GameRecord record = gameRecordRepository.findById(recordId).orElse(null);
        if (record == null || updates == null) return false;
        GameRecord patch = objectMapper.convertValue(updates, GameRecord.class);
        PartialUpdate.copyNonNull(patch, record, "recordId", "userId", "createTime");
        gameRecordRepository.save(record);
        return true;
    }

    @Transactional
    public void deleteGameRecord(Integer recordId) {
        monsterDataRepository.deleteByRecordId(recordId);
        if (gameRecordRepository.existsById(recordId)) {
            gameRecordRepository.deleteById(recordId);
        }
    }

    @Transactional
    public void deleteUserGameData(Integer userId) {
        monsterDataRepository.deleteByUserId(userId);
        gameRecordRepository.deleteByUserId(userId);
        characterStatsRepository.deleteByUserId(userId);
    }

    public Map<String, Object> getCharacterStats(int page, int pageSize, Integer userId, String charType, String charValue) {
        AdminFilter<CharacterStats> f = AdminFilter.of(CharacterStats.class)
                .eq("userId", userId).eq("charType", charType).eq("charValue", charValue);
        return AdminPageSupport.pageMap("items", characterStatsRepository.findAll(f, pageable(page, pageSize, "statId")));
    }

    public Map<String, Object> getMonsterData(Integer recordId, int page, int pageSize) {
        return AdminPageSupport.pageMap("items", monsterDataRepository.findByRecordId(recordId, pageable(page, pageSize, null)));
    }

    public Map<String, Object> getStringParents(int page, int pageSize, Integer userId) {
        AdminFilter<StringParent> f = AdminFilter.of(StringParent.class).eq("userId", userId);
        return AdminPageSupport.pageMap("items", stringParentRepository.findAll(f, pageable(page, pageSize, "id")));
    }

    public long countRecords() {
        return gameRecordRepository.count();
    }

    public long countRecordsSince(java.util.Date since) {
        return gameRecordRepository.count(AdminFilter.of(GameRecord.class).between("createTime", since, null));
    }

    public long countDistinctUsersSince(java.util.Date since) {
        return gameRecordRepository.countDistinctUsersSince(since);
    }

    private PageRequest pageable(int page, int pageSize, String sortDescField) {
        int p = Math.max(0, page - 1);
        int size = Math.min(200, Math.max(1, pageSize));
        return sortDescField == null ? PageRequest.of(p, size) : PageRequest.of(p, size, Sort.by(Sort.Direction.DESC, sortDescField));
    }
}
