package com.typinggame.game.domain.game.service.impl;

import com.typinggame.dto.game.GameCharTypeConfigDTO;
import com.typinggame.dto.game.GameCharTypeConfigUpdateDTO;
import com.typinggame.enums.GameMode;
import com.typinggame.game.domain.game.entity.GameCharTypeConfig;
import com.typinggame.game.domain.game.entity.SystemGameModeConfig;
import com.typinggame.game.domain.game.repository.GameCharTypeConfigRepository;
import com.typinggame.game.domain.game.repository.GameModeConfigRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 字符类型配置护栏：默认值、大小写/空格归一、非法与空选择拒绝，
 * 以及「模式配置缺失时按内存默认、不落库」的边界。
 */
class CharacterConfigServiceImplTest {

    private static final Integer USER_ID = 7;
    private static final String DEFAULT_TYPES = "lower,upper,number,punct";

    private GameModeConfigRepository modeConfigRepository;
    private GameCharTypeConfigRepository charTypeConfigRepository;
    private CharacterConfigServiceImpl service;

    @BeforeEach
    void setUp() {
        modeConfigRepository = mock(GameModeConfigRepository.class);
        charTypeConfigRepository = mock(GameCharTypeConfigRepository.class);
        service = new CharacterConfigServiceImpl(modeConfigRepository, charTypeConfigRepository);
        when(charTypeConfigRepository.save(any(GameCharTypeConfig.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void modeConfigMissingFallsBackToInMemoryDefaults() {
        when(modeConfigRepository.findByModeName(GameMode.ENDLESS_ADAPT.name())).thenReturn(Optional.empty());

        GameCharTypeConfigDTO dto = service.getCharTypes(USER_ID, "endless");

        assertEquals("endless", dto.getGameMode());
        assertEquals(DEFAULT_TYPES, dto.getCharType());
        assertEquals(List.of("lower", "upper", "number", "punct"), dto.getCharTypes());
        verify(charTypeConfigRepository, never()).save(any(GameCharTypeConfig.class));
    }

    @Test
    void existingConfigIsParsedAndNormalized() {
        when(modeConfigRepository.findByModeName(GameMode.WORD_SOURCE.name()))
                .thenReturn(Optional.of(modeConfig(5)));
        GameCharTypeConfig stored = new GameCharTypeConfig();
        stored.setCharType(" Upper , lower ,, number ");
        when(charTypeConfigRepository.findByUserIdAndGameModeId(USER_ID, 5)).thenReturn(Optional.of(stored));

        assertEquals(List.of("upper", "lower", "number"), service.resolveCharTypes(USER_ID, GameMode.WORD_SOURCE));
        assertEquals("dictionary", service.getCharTypes(USER_ID, "dictionary").getGameMode());
    }

    @Test
    void updateDeduplicatesAndTrimsListValues() {
        when(modeConfigRepository.findByModeName(GameMode.ENDLESS_ADAPT.name()))
                .thenReturn(Optional.of(modeConfig(1)));
        GameCharTypeConfig stored = new GameCharTypeConfig();
        stored.setCharType(DEFAULT_TYPES);
        when(charTypeConfigRepository.findByUserIdAndGameModeId(USER_ID, 1)).thenReturn(Optional.of(stored));
        GameCharTypeConfigUpdateDTO request = new GameCharTypeConfigUpdateDTO(
                "endless", null, java.util.Arrays.asList("Number", " lower ", "number", null));

        assertTrue(service.updateCharTypes(USER_ID, request));
        assertEquals("number,lower", stored.getCharType());
        verify(charTypeConfigRepository).save(stored);
    }

    @Test
    void updateFallsBackToCommaStringWhenListMissing() {
        when(modeConfigRepository.findByModeName(GameMode.LIMIT_TIME.name()))
                .thenReturn(Optional.of(modeConfig(3)));
        GameCharTypeConfig stored = new GameCharTypeConfig();
        stored.setCharType(DEFAULT_TYPES);
        when(charTypeConfigRepository.findByUserIdAndGameModeId(USER_ID, 3)).thenReturn(Optional.of(stored));
        GameCharTypeConfigUpdateDTO request = new GameCharTypeConfigUpdateDTO("limit", "punct, chinese", null);

        service.updateCharTypes(USER_ID, request);

        assertEquals("punct,chinese", stored.getCharType());
    }

    @Test
    void updateCreatesDefaultRowWhenUserHasNoConfig() {
        when(modeConfigRepository.findByModeName(GameMode.ENDLESS_ADAPT.name()))
                .thenReturn(Optional.of(modeConfig(1)));
        when(charTypeConfigRepository.findByUserIdAndGameModeId(USER_ID, 1)).thenReturn(Optional.empty());
        GameCharTypeConfigUpdateDTO request = new GameCharTypeConfigUpdateDTO("endless", "special", null);

        service.updateCharTypes(USER_ID, request);

        verify(charTypeConfigRepository, times(2)).save(any(GameCharTypeConfig.class));
        verify(charTypeConfigRepository).findByUserIdAndGameModeId(USER_ID, 1);
    }

    @Test
    void unknownCharTypeIsRejected() {
        when(modeConfigRepository.findByModeName(GameMode.ENDLESS_ADAPT.name()))
                .thenReturn(Optional.of(modeConfig(1)));
        GameCharTypeConfigUpdateDTO request = new GameCharTypeConfigUpdateDTO("endless", "emoji", null);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.updateCharTypes(USER_ID, request));

        assertTrue(error.getMessage().contains("不支持的字符类型"));
        verify(charTypeConfigRepository, never()).save(any(GameCharTypeConfig.class));
    }

    @Test
    void emptySelectionIsRejected() {
        when(modeConfigRepository.findByModeName(GameMode.ENDLESS_ADAPT.name()))
                .thenReturn(Optional.of(modeConfig(1)));
        GameCharTypeConfigUpdateDTO request = new GameCharTypeConfigUpdateDTO("endless", " , ", List.of());

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.updateCharTypes(USER_ID, request));

        assertTrue(error.getMessage().contains("至少选择一种字符类型"));
    }

    @Test
    void nullRequestRejectedInsteadOfSilentlyResetting() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.updateCharTypes(USER_ID, null));

        assertTrue(error.getMessage().contains("至少选择一种字符类型"));
        verify(charTypeConfigRepository, never()).save(any(GameCharTypeConfig.class));
    }

    private SystemGameModeConfig modeConfig(int id) {
        SystemGameModeConfig config = new SystemGameModeConfig();
        config.setId(id);
        return config;
    }
}
