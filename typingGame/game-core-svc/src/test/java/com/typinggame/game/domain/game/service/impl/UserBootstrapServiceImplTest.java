package com.typinggame.game.domain.game.service.impl;

import com.typinggame.game.domain.game.entity.GameCharTypeConfig;
import com.typinggame.game.domain.game.entity.SystemGameModeConfig;
import com.typinggame.game.domain.game.entity.SystemMonsterConfig;
import com.typinggame.game.domain.game.entity.UserGameModeConfig;
import com.typinggame.game.domain.game.entity.UserMonsterConfig;
import com.typinggame.game.domain.game.repository.GameCharTypeConfigRepository;
import com.typinggame.game.domain.game.repository.GameModeConfigRepository;
import com.typinggame.game.domain.game.repository.SystemMonsterConfigRepository;
import com.typinggame.game.domain.game.repository.UserGameModeConfigRepository;
import com.typinggame.game.domain.game.repository.UserMonsterConfigRepository;
import com.typinggame.game.domain.model.service.UserModelService;
import com.typinggame.game.support.client.UserProfileClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 用户初始化契约：空/不存在用户跳过，系统模式与怪物配置复制到用户维度，
 * 缺省值补齐，已存在的字符类型配置不重复写入。
 */
@ExtendWith(MockitoExtension.class)
class UserBootstrapServiceImplTest {

    @Mock
    private UserProfileClient userProfileClient;
    @Mock
    private UserModelService userModelService;
    @Mock
    private UserGameModeConfigRepository userGameModeConfigRepository;
    @Mock
    private GameModeConfigRepository gameModeConfigRepository;
    @Mock
    private UserMonsterConfigRepository userMonsterConfigRepository;
    @Mock
    private SystemMonsterConfigRepository systemMonsterConfigRepository;
    @Mock
    private GameCharTypeConfigRepository gameCharTypeConfigRepository;

    @InjectMocks
    private UserBootstrapServiceImpl service;

    @Test
    void bootstrapSkipsNullUser() {
        service.bootstrapUser(null);

        verifyNoInteractions(userProfileClient, userModelService, gameModeConfigRepository);
    }

    @Test
    void bootstrapSkipsWhenUserProfileMissing() {
        when(userProfileClient.exists(7)).thenReturn(false);

        service.bootstrapUser(7);

        verifyNoInteractions(userModelService);
    }

    @Test
    void bootstrapSkipsCopiesWhenSystemConfigsEmpty() {
        when(userProfileClient.exists(7)).thenReturn(true);
        when(gameModeConfigRepository.findAll()).thenReturn(List.of());
        when(systemMonsterConfigRepository.findAll()).thenReturn(List.of());

        service.bootstrapUser(7);

        verify(userModelService).bootstrapUserModelParams(7);
        verifyNoInteractions(userGameModeConfigRepository, userMonsterConfigRepository, gameCharTypeConfigRepository);
    }

    @Test
    void bootstrapCopiesSystemConfigsWithDefaults() {
        SystemGameModeConfig defaultMode = new SystemGameModeConfig();
        defaultMode.setId(1);
        defaultMode.setModeName("endless");
        SystemGameModeConfig explicitMode = new SystemGameModeConfig();
        explicitMode.setId(2);
        explicitMode.setModeName("limit");
        explicitMode.setMonster_init_num(5);
        explicitMode.setMonster_type_pro("{\"SMART\":1}");
        when(gameModeConfigRepository.findAll()).thenReturn(List.of(defaultMode, explicitMode));

        SystemMonsterConfig defaultMonster = new SystemMonsterConfig();
        defaultMonster.setType("NORMAL");
        SystemMonsterConfig explicitMonster = new SystemMonsterConfig();
        explicitMonster.setType("SMART");
        explicitMonster.setInitSpeed(2.5D);
        explicitMonster.setInitStrLength(6);
        when(systemMonsterConfigRepository.findAll()).thenReturn(List.of(defaultMonster, explicitMonster));

        when(gameCharTypeConfigRepository.findByUserIdAndGameModeId(7, 1))
                .thenReturn(Optional.of(new GameCharTypeConfig()));
        when(gameCharTypeConfigRepository.findByUserIdAndGameModeId(7, 2))
                .thenReturn(Optional.empty());
        when(userProfileClient.exists(7)).thenReturn(true);

        service.bootstrapUser(7);

        verify(userModelService).bootstrapUserModelParams(7);

        ArgumentCaptor<UserGameModeConfig> modeCaptor = ArgumentCaptor.forClass(UserGameModeConfig.class);
        verify(userGameModeConfigRepository, org.mockito.Mockito.times(2)).save(modeCaptor.capture());
        assertThat(modeCaptor.getAllValues().get(0).getModeName()).isEqualTo("endless");
        assertThat(modeCaptor.getAllValues().get(0).getMonsterInitNum()).isEqualTo(3);
        assertThat(modeCaptor.getAllValues().get(0).getMonsterTypePro()).contains("NORMAL");
        assertThat(modeCaptor.getAllValues().get(1).getMonsterInitNum()).isEqualTo(5);
        assertThat(modeCaptor.getAllValues().get(1).getMonsterTypePro()).isEqualTo("{\"SMART\":1}");

        ArgumentCaptor<UserMonsterConfig> monsterCaptor = ArgumentCaptor.forClass(UserMonsterConfig.class);
        verify(userMonsterConfigRepository, org.mockito.Mockito.times(2)).save(monsterCaptor.capture());
        assertThat(monsterCaptor.getAllValues().get(0).getInitSpeed()).isEqualByComparingTo("1");
        assertThat(monsterCaptor.getAllValues().get(0).getInitStrLength()).isEqualTo(3);
        assertThat(monsterCaptor.getAllValues().get(1).getInitSpeed()).isEqualByComparingTo("2.5");
        assertThat(monsterCaptor.getAllValues().get(1).getInitStrLength()).isEqualTo(6);
        assertThat(monsterCaptor.getAllValues().get(0).getUpdatedAt()).isNotNull();

        ArgumentCaptor<GameCharTypeConfig> charTypeCaptor = ArgumentCaptor.forClass(GameCharTypeConfig.class);
        verify(gameCharTypeConfigRepository).save(charTypeCaptor.capture());
        GameCharTypeConfig charType = charTypeCaptor.getValue();
        assertThat(charType.getUserId()).isEqualTo(7);
        assertThat(charType.getGameModeId()).isEqualTo(2);
        assertThat(charType.getCharType()).isEqualTo("lower,upper,number,punct,operator,chinese,special");
        assertThat(charType.getCreateTime()).isNotNull();
        assertThat(charType.getUpdateTime()).isNotNull();
    }

    @Test
    void bootstrapDoesNotCreateCharTypeWhenAllModesAlreadyConfigured() {
        when(userProfileClient.exists(7)).thenReturn(true);
        SystemGameModeConfig mode = new SystemGameModeConfig();
        mode.setId(1);
        mode.setModeName("endless");
        mode.setMonster_init_num(2);
        mode.setMonster_type_pro("{}");
        when(gameModeConfigRepository.findAll()).thenReturn(List.of(mode));
        when(systemMonsterConfigRepository.findAll()).thenReturn(List.of());
        when(gameCharTypeConfigRepository.findByUserIdAndGameModeId(7, 1))
                .thenReturn(Optional.of(new GameCharTypeConfig()));

        service.bootstrapUser(7);

        verify(gameCharTypeConfigRepository, never()).save(org.mockito.ArgumentMatchers.any());
    }
}
