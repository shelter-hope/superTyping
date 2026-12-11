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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

class AccountDataDeletionServiceImplTest {

    private MonsterParentRelationRepository parentRelationRepository;
    private MonsterAttemptRepository attemptRepository;
    private GameRoundRepository roundRepository;
    private GameSessionRepository sessionRepository;
    private MonsterDataRepository monsterDataRepository;
    private GameRecordRepository recordRepository;
    private CharacterStatsRepository characterStatsRepository;
    private KeyConfusionRepository keyConfusionRepository;
    private UserModelParamsRepository modelParamsRepository;
    private UserModelAdaptLogRepository adaptLogRepository;
    private StringParentRepository stringParentRepository;
    private UserGameModeConfigRepository modeConfigRepository;
    private UserMonsterConfigRepository monsterConfigRepository;
    private GameLeaderboardEntryRepository leaderboardRepository;
    private AccountDataDeletionServiceImpl service;

    @BeforeEach
    void setUp() {
        parentRelationRepository = mock(MonsterParentRelationRepository.class);
        attemptRepository = mock(MonsterAttemptRepository.class);
        roundRepository = mock(GameRoundRepository.class);
        sessionRepository = mock(GameSessionRepository.class);
        monsterDataRepository = mock(MonsterDataRepository.class);
        recordRepository = mock(GameRecordRepository.class);
        characterStatsRepository = mock(CharacterStatsRepository.class);
        keyConfusionRepository = mock(KeyConfusionRepository.class);
        modelParamsRepository = mock(UserModelParamsRepository.class);
        adaptLogRepository = mock(UserModelAdaptLogRepository.class);
        stringParentRepository = mock(StringParentRepository.class);
        modeConfigRepository = mock(UserGameModeConfigRepository.class);
        monsterConfigRepository = mock(UserMonsterConfigRepository.class);
        leaderboardRepository = mock(GameLeaderboardEntryRepository.class);
        service = new AccountDataDeletionServiceImpl(parentRelationRepository, attemptRepository, roundRepository,
                sessionRepository, monsterDataRepository, recordRepository, characterStatsRepository,
                keyConfusionRepository, modelParamsRepository, adaptLogRepository, stringParentRepository,
                modeConfigRepository, monsterConfigRepository, leaderboardRepository);
    }

    @Test
    void deletesEveryOwnedTable() {
        assertThat(service.deleteUserData(9)).isTrue();

        verify(parentRelationRepository).deleteByUserAttempts(9);
        verify(attemptRepository).deleteByUserSessions(9);
        verify(roundRepository).deleteByUserSessions(9);
        verify(sessionRepository).deleteByUserId(9);
        verify(monsterDataRepository).deleteByUserId(9);
        verify(recordRepository).deleteByUserId(9);
        verify(characterStatsRepository).deleteByUserId(9);
        verify(keyConfusionRepository).deleteByUserId(9);
        verify(modelParamsRepository).deleteByUserId(9);
        verify(adaptLogRepository).deleteByUserId(9);
        verify(stringParentRepository).deleteByUserId(9);
        verify(modeConfigRepository).deleteByUserId(9);
        verify(monsterConfigRepository).deleteByUserId(9);
        verify(leaderboardRepository).deleteByUserId(9);
    }

    @Test
    void ignoresNullUserId() {
        assertThat(service.deleteUserData(null)).isFalse();
        verifyNoInteractions(parentRelationRepository, attemptRepository, roundRepository, sessionRepository,
                monsterDataRepository, recordRepository, characterStatsRepository, keyConfusionRepository,
                modelParamsRepository, adaptLogRepository, stringParentRepository, modeConfigRepository,
                monsterConfigRepository, leaderboardRepository);
    }
}
