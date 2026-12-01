package com.typinggame.game.domain.record.service;

import com.typinggame.dto.game.GameRecordUploadDTO;
import com.typinggame.dto.game.GameRecordUploadResultDTO;
import com.typinggame.game.domain.record.entity.GameRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Date;
import java.util.List;

/**
 * 领域服务接口。
 */
public interface GameRecordService {
    GameRecordUploadResultDTO saveRecord(Integer userId, GameRecordUploadDTO recordDTO);

    List<GameRecord> getRecords(Integer userId, String mode, Integer limit, Date startDate, Date endDate);

    Page<GameRecord> getAllRecords(Pageable pageable, String searchTerm, String gameMode);

    boolean updateRecord(Integer recordId, GameRecord updates);

    void deleteRecord(Integer recordId);

    GameRecord getRecordDetail(Long id);

    GameRecord getBestRecord(Integer userId, String mode);
}