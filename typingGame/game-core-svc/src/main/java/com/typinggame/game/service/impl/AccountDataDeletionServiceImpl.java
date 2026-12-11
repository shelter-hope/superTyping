package com.typinggame.game.service.impl;

import com.typinggame.game.domain.game.repository.GameRoundRepository;
import com.typinggame.game.domain.game.repository.GameSessionRepository;
import com.typinggame.game.domain.game.repository.MonsterAttemptRepository;
import com.typinggame.game.domain.game.repository.MonsterDataRepository;
import com.typinggame.game.domain.game.repository.MonsterParentRelationRepository;
import com.typinggame.game.domain.game.repository.StringParentRepository;
import com.typinggame.game.domain.game.repository.UserGameModeConfigRepository;
import com.typinggame.game.domain.game.repository.UserMonsterConfigRepository;
import com.typinggame.game.domain.leaderboard.repository.GameLeaderboardEntryRepository;
import com.typinggame.game.domain.model.repository.UserModelAdaptLogRepository;
import com.typinggame.game.domain.model.repository.UserModelParamsRepository;
import com.typinggame.game.domain.record.repository.GameRecordRepository;
import com.typinggame.game.domain.stats.repository.CharacterStatsRepository;
import com.typinggame.game.domain.stats.repository.KeyConfusionRepository;
import com.typinggame.game.service.AccountDataDeletionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 账号注销清理实现：按外键依赖从子表到主表顺序删除，单事务保证要么全部清空、要么保持原状。
 * 顺序刻意先删怪物遗传关系与尝试、轮次再删会话，避免悬挂引用；会话/对局删除均按 userId 覆盖。
 */
@Service
public class AccountDataDeletionServiceImpl implements AccountDataDeletionService {

    private static final Logger log = LoggerFactory.getLogger(AccountDataDeletionServiceImpl.class);

    private final MonsterParentRelationRepository monsterParentRelationRepository;
    private final MonsterAttemptRepository monsterAttemptRepository;
    private final GameRoundRepository gameRoundRepository;
    private final GameSessionRepository gameSessionRepository;
    private final MonsterDataRepository monsterDataRepository;
    private final GameRecordRepository gameRecordRepository;
    private final CharacterStatsRepository characterStatsRepository;
    private final KeyConfusionRepository keyConfusionRepository;
    private final UserModelParamsRepository userModelParamsRepository;
    private final UserModelAdaptLogRepository userModelAdaptLogRepository;
    private final StringParentRepository stringParentRepository;
    private final UserGameModeConfigRepository userGameModeConfigRepository;
    private final UserMonsterConfigRepository userMonsterConfigRepository;
    private final GameLeaderboardEntryRepository gameLeaderboardEntryRepository;

    public AccountDataDeletionServiceImpl(MonsterParentRelationRepository monsterParentRelationRepository,
                                          MonsterAttemptRepository monsterAttemptRepository,
                                          GameRoundRepository gameRoundRepository,
                                          GameSessionRepository gameSessionRepository,
                                          MonsterDataRepository monsterDataRepository,
                                          GameRecordRepository gameRecordRepository,
                                          CharacterStatsRepository characterStatsRepository,
                                          KeyConfusionRepository keyConfusionRepository,
                                          UserModelParamsRepository userModelParamsRepository,
                                          UserModelAdaptLogRepository userModelAdaptLogRepository,
                                          StringParentRepository stringParentRepository,
                                          UserGameModeConfigRepository userGameModeConfigRepository,
                                          UserMonsterConfigRepository userMonsterConfigRepository,
                                          GameLeaderboardEntryRepository gameLeaderboardEntryRepository) {
        this.monsterParentRelationRepository = monsterParentRelationRepository;
        this.monsterAttemptRepository = monsterAttemptRepository;
        this.gameRoundRepository = gameRoundRepository;
        this.gameSessionRepository = gameSessionRepository;
        this.monsterDataRepository = monsterDataRepository;
        this.gameRecordRepository = gameRecordRepository;
        this.characterStatsRepository = characterStatsRepository;
        this.keyConfusionRepository = keyConfusionRepository;
        this.userModelParamsRepository = userModelParamsRepository;
        this.userModelAdaptLogRepository = userModelAdaptLogRepository;
        this.stringParentRepository = stringParentRepository;
        this.userGameModeConfigRepository = userGameModeConfigRepository;
        this.userMonsterConfigRepository = userMonsterConfigRepository;
        this.gameLeaderboardEntryRepository = gameLeaderboardEntryRepository;
    }

    @Override
    @Transactional
    public boolean deleteUserData(Integer userId) {
        if (userId == null) {
            return false;
        }
        monsterParentRelationRepository.deleteByUserAttempts(userId);
        monsterAttemptRepository.deleteByUserSessions(userId);
        gameRoundRepository.deleteByUserSessions(userId);
        gameSessionRepository.deleteByUserId(userId);
        monsterDataRepository.deleteByUserId(userId);
        gameRecordRepository.deleteByUserId(userId);
        characterStatsRepository.deleteByUserId(userId);
        keyConfusionRepository.deleteByUserId(userId);
        userModelParamsRepository.deleteByUserId(userId);
        userModelAdaptLogRepository.deleteByUserId(userId);
        stringParentRepository.deleteByUserId(userId);
        userGameModeConfigRepository.deleteByUserId(userId);
        userMonsterConfigRepository.deleteByUserId(userId);
        gameLeaderboardEntryRepository.deleteByUserId(userId);
        log.info("账号注销已清理 game-core 数据, userId={}", userId);
        return true;
    }
}
