package com.typinggame.game.domain.record.service;

import com.typinggame.dto.game.GameRecordUploadDTO;
import com.typinggame.game.domain.record.entity.GameRecord;
import com.typinggame.game.domain.game.entity.MonsterData;

import java.math.BigDecimal;
import java.util.List;

/**
 * 领域服务接口。
 */
public interface GameRecordPostProcessService {
    BigDecimal process(Integer userId, GameRecord record, GameRecordUploadDTO uploadDTO, List<MonsterData> monsters);
}
