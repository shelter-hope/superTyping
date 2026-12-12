package com.typinggame.game.service.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.game.domain.game.entity.SystemGameModeConfig;
import com.typinggame.game.domain.game.entity.SystemMonsterCommoConfig;
import com.typinggame.game.domain.game.entity.SystemMonsterConfig;
import com.typinggame.game.domain.game.entity.SystemMonsterTypeConfig;
import com.typinggame.game.domain.game.entity.SystemParam;
import com.typinggame.game.domain.game.entity.UserGameModeConfig;
import com.typinggame.game.domain.game.entity.UserMonsterConfig;
import com.typinggame.game.domain.game.repository.GameModeConfigRepository;
import com.typinggame.game.domain.game.repository.SystemMonsterCommoConfigRepository;
import com.typinggame.game.domain.game.repository.SystemMonsterConfigRepository;
import com.typinggame.game.domain.game.repository.SystemMonsterTypeConfigRepository;
import com.typinggame.game.domain.game.repository.SystemParamRepository;
import com.typinggame.game.domain.game.repository.UserGameModeConfigRepository;
import com.typinggame.game.domain.game.repository.UserMonsterConfigRepository;
import com.typinggame.game.domain.model.entity.ModelConstant;
import com.typinggame.game.domain.model.entity.ModelInitParams;
import com.typinggame.game.domain.model.entity.UserModelAdaptLog;
import com.typinggame.game.domain.model.entity.UserModelParams;
import com.typinggame.game.domain.model.repository.ModelConstantRepository;
import com.typinggame.game.domain.model.repository.ModelInitParamsRepository;
import com.typinggame.game.domain.model.repository.UserModelAdaptLogRepository;
import com.typinggame.game.domain.model.repository.UserModelParamsRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 管理端配置读取与维护契约：分页元数据、字段级校验、局部更新的空值保护、
 * 怪物占比的 JSON 序列化，以及自适应日志按日聚合的均值/峰值口径。
 */
@ExtendWith(MockitoExtension.class)
class ConfigAdminServiceTest {

    @Mock
    private SystemParamRepository systemParamRepository;
    @Mock
    private SystemMonsterTypeConfigRepository systemMonsterTypeConfigRepository;
    @Mock
    private SystemMonsterCommoConfigRepository systemMonsterCommoConfigRepository;
    @Mock
    private SystemMonsterConfigRepository systemMonsterConfigRepository;
    @Mock
    private ModelConstantRepository modelConstantRepository;
    @Mock
    private ModelInitParamsRepository modelInitParamsRepository;
    @Mock
    private GameModeConfigRepository gameModeConfigRepository;
    @Mock
    private UserModelAdaptLogRepository userModelAdaptLogRepository;
    @Mock
    private UserGameModeConfigRepository userGameModeConfigRepository;
    @Mock
    private UserMonsterConfigRepository userMonsterConfigRepository;
    @Mock
    private UserModelParamsRepository userModelParamsRepository;

    private ConfigAdminService service;

    @BeforeEach
    void setUp() {
        service = new ConfigAdminService(systemParamRepository, systemMonsterTypeConfigRepository,
                systemMonsterCommoConfigRepository, systemMonsterConfigRepository, modelConstantRepository,
                modelInitParamsRepository, gameModeConfigRepository, userModelAdaptLogRepository,
                userGameModeConfigRepository, userMonsterConfigRepository, userModelParamsRepository,
                new ObjectMapper());
    }

    @Test
    void pagedQueriesReturnPageMetadataAndClampPageSize() {
        Pageable requested = org.springframework.data.domain.PageRequest.of(0, 10);
        when(userGameModeConfigRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new UserGameModeConfig(), new UserGameModeConfig(),
                        new UserGameModeConfig()), requested, 3));
        when(userMonsterConfigRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new UserMonsterConfig()), requested, 1));
        when(userModelParamsRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new UserModelParams()), requested, 1));
        when(systemParamRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new SystemParam()), requested, 1));
        when(modelConstantRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new ModelConstant()), requested, 1));
        when(modelInitParamsRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new ModelInitParams()), requested, 1));
        when(gameModeConfigRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(new SystemGameModeConfig()), requested, 1));

        assertPageMetadata(service.getUserGameModeConfigs(1, 10, 7, "endless"), "items", 3, 1, 10);
        assertPageMetadata(service.getUserMonsterConfigs(1, 10, 7, "NORMAL"), "items", 1, 1, 10);
        assertPageMetadata(service.getUserModelParams(1, 10, 7, "endless"), "items", 1, 1, 10);
        assertPageMetadata(service.getSystemParams(0, 1000, "max"), "items", 1, 1, 10);
        assertPageMetadata(service.getModelConstants(1, 10), "items", 1, 1, 10);
        assertPageMetadata(service.getModelInitParams(1, 10), "items", 1, 1, 10);
        assertPageMetadata(service.getGameModeConfigs(1, 10), "items", 1, 1, 10);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(systemParamRepository).findAll(any(Specification.class), captor.capture());
        // page<1 归零，pageSize 上限 200
        assertThat(captor.getValue().getPageNumber()).isZero();
        assertThat(captor.getValue().getPageSize()).isEqualTo(200);
    }

    @Test
    void listQueriesConvertEntitiesToPlainMaps() {
        SystemMonsterTypeConfig type = new SystemMonsterTypeConfig();
        type.setType("NORMAL");
        when(systemMonsterTypeConfigRepository.findAll()).thenReturn(List.of(type));
        SystemMonsterCommoConfig common = new SystemMonsterCommoConfig();
        common.setMinStrLength(1);
        when(systemMonsterCommoConfigRepository.findAll()).thenReturn(List.of(common));
        SystemMonsterConfig monster = new SystemMonsterConfig();
        monster.setType("NORMAL");
        when(systemMonsterConfigRepository.findAll()).thenReturn(List.of(monster));
        ModelInitParams initParams = new ModelInitParams();
        initParams.setGameMode("endless");
        when(modelInitParamsRepository.findByGameMode("endless")).thenReturn(List.of(initParams));

        assertThat(service.getSystemMonsterTypeConfigs()).extracting(item -> item.get("type"))
                .containsExactly("NORMAL");
        assertThat(service.getSystemMonsterCommonConfigs()).hasSize(1);
        assertThat(service.getMonsterConfigs()).extracting(item -> item.get("type"))
                .containsExactly("NORMAL");
        assertThat(service.getModelInitParamsByMode("endless")).extracting(item -> item.get("gameMode"))
                .containsExactly("endless");
    }

    @Test
    void updateMonsterConfigAppliesValidatedFields() {
        SystemMonsterConfig config = new SystemMonsterConfig();
        when(systemMonsterConfigRepository.findByType("NORMAL")).thenReturn(Optional.of(config));

        service.updateMonsterConfig("NORMAL", Map.of(
                "score", 10,
                "initSpeed", "2.5",
                "initStrLength", 4,
                "description", "快速怪"));

        assertThat(config.getScore()).isEqualTo(10);
        assertThat(config.getInitSpeed()).isEqualTo(2.5D);
        assertThat(config.getInitStrLength()).isEqualTo(4);
        assertThat(config.getDescription()).isEqualTo("快速怪");
        verify(systemMonsterConfigRepository).save(config);
    }

    @Test
    void updateMonsterConfigRejectsUnknownTypeAndInvalidValues() {
        when(systemMonsterConfigRepository.findByType("MISSING")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateMonsterConfig("MISSING", Map.of("score", 1)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("怪物类型不存在");

        SystemMonsterConfig config = new SystemMonsterConfig();
        when(systemMonsterConfigRepository.findByType("NORMAL")).thenReturn(Optional.of(config));

        assertThatThrownBy(() -> service.updateMonsterConfig("NORMAL", Map.of("score", -1)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("积分不能为负数");
        assertThatThrownBy(() -> service.updateMonsterConfig("NORMAL", Map.of("initSpeed", "0")))
                .isInstanceOf(BusinessException.class)
                .hasMessage("初始速度必须大于 0");
        assertThatThrownBy(() -> service.updateMonsterConfig("NORMAL", Map.of("initStrLength", 0)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("初始长度至少为 1");
        assertThatThrownBy(() -> service.updateMonsterConfig("NORMAL", Map.of("score", "abc")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("必须是数字");
    }

    @Test
    void partialUpdatesCopyNonNullFieldsAndGuardMissingRows() {
        ModelConstant constant = new ModelConstant();
        constant.setConstantId(1);
        when(modelConstantRepository.findById(1)).thenReturn(Optional.of(constant));
        when(modelConstantRepository.findById(2)).thenReturn(Optional.empty());
        ModelInitParams initParams = new ModelInitParams();
        initParams.setParamId(1);
        when(modelInitParamsRepository.findById(1)).thenReturn(Optional.of(initParams));
        SystemMonsterTypeConfig type = new SystemMonsterTypeConfig();
        type.setId(1);
        when(systemMonsterTypeConfigRepository.findById(1)).thenReturn(Optional.of(type));
        SystemMonsterCommoConfig common = new SystemMonsterCommoConfig();
        common.setId(1);
        when(systemMonsterCommoConfigRepository.findById(1)).thenReturn(Optional.of(common));

        assertThat(service.updateModelConstant(1, Map.of("maxSpeed", "300"))).isTrue();
        assertThat(constant.getMaxSpeed()).isEqualByComparingTo("300");
        assertThat(constant.getUpdateTime()).isNotNull();
        assertThat(service.updateModelConstant(2, Map.of())).isFalse();
        assertThat(service.updateModelConstant(1, null)).isFalse();

        assertThat(service.updateModelInitParam(1, Map.of("initDifficulty", "0.5"))).isTrue();
        assertThat(initParams.getInitDifficulty()).isEqualByComparingTo("0.5");

        assertThat(service.updateMonsterTypeConfig(1, Map.of("score", 50))).isTrue();
        assertThat(type.getScore()).isEqualTo(50);
        assertThat(service.updateMonsterTypeConfig(1, null)).isFalse();

        assertThat(service.updateMonsterCommonConfig(1, Map.of("minSpeed", "1.2"))).isTrue();
        assertThat(common.getMinSpeed()).isEqualByComparingTo("1.2");

        verify(modelConstantRepository).save(constant);
        verify(modelInitParamsRepository).save(initParams);
        verify(systemMonsterTypeConfigRepository).save(type);
        verify(systemMonsterCommoConfigRepository).save(common);
    }

    @Test
    void updateGameModeConfigHandlesJsonAndValidatesInitNum() {
        SystemGameModeConfig config = new SystemGameModeConfig();
        when(gameModeConfigRepository.findById(1)).thenReturn(Optional.of(config));
        when(gameModeConfigRepository.findById(2)).thenReturn(Optional.empty());

        service.updateGameModeConfig(1, Map.of(
                "description", "限时",
                "mode_k0", "0.2",
                "monster_init_num", 4,
                "monster_type_pro", Map.of("NORMAL", 0.5)));

        assertThat(config.getDescription()).isEqualTo("限时");
        assertThat(config.getMode_k0()).isEqualByComparingTo("0.2");
        assertThat(config.getMonster_init_num()).isEqualTo(4);
        assertThat(config.getMonster_type_pro()).contains("NORMAL");
        assertThat(config.getUpdateTime()).isNotNull();

        service.updateGameModeConfig(1, Map.of("monster_type_pro", "{\"SMART\":1}"));
        assertThat(config.getMonster_type_pro()).isEqualTo("{\"SMART\":1}");

        assertThatThrownBy(() -> service.updateGameModeConfig(1, Map.of("monster_init_num", 0)))
                .isInstanceOf(BusinessException.class)
                .hasMessage("初始怪物数量至少为 1");
        assertThatThrownBy(() -> service.updateGameModeConfig(2, Map.of()))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("游戏模式配置不存在");
        assertThatThrownBy(() -> service.updateGameModeConfig(1, Map.of("monster_type_pro", Map.of("bad", new Object()))))
                .isInstanceOf(BusinessException.class)
                .hasMessage("配置无法序列化为 JSON");
    }

    @Test
    void adaptLogsPagingAndDateFormatValidation() {
        UserModelAdaptLog log = adaptLog(3, "0.40", 1);
        Pageable requested = org.springframework.data.domain.PageRequest.of(0, 10);
        when(userModelAdaptLogRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(log), requested, 1));

        Map<String, Object> result = service.getAdaptLogs(1, 10, 7, "endless", "2026-12-01", "2026-12-10");

        assertThat((List<?>) result.get("logs")).hasSize(1);
        assertThat(result.get("total")).isEqualTo(1L);

        assertThatThrownBy(() -> service.getAdaptLogs(1, 10, 7, "endless", "2026/12/01", null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("日期格式应为 yyyy-MM-dd");
    }

    @Test
    void adaptLogTrendGroupsByDayAndComputesAverages() {
        UserModelAdaptLog first = adaptLog(3, "0.40", 1);
        UserModelAdaptLog second = adaptLog(null, "0.60", 1);
        UserModelAdaptLog otherDay = adaptLog(null, null, 2);
        when(userModelAdaptLogRepository.findAll(any(Specification.class), any(Sort.class)))
                .thenReturn(List.of(first, second, otherDay));

        List<Map<String, Object>> trend = service.getAdaptLogTrend(7, "endless", "2026-12-01", "2026-12-02");

        assertThat(trend).hasSize(2);
        assertThat(trend.get(0)).containsEntry("date", "2026-12-01")
                .containsEntry("count", 2)
                .containsEntry("maxRound", 3);
        assertThat(trend.get(0).get("avgAfterDifficulty")).isEqualTo(new BigDecimal("0.50"));
        assertThat(trend.get(1)).containsEntry("maxRound", 0);
        assertThat(trend.get(1).get("avgAfterDifficulty")).isNull();
    }

    @Test
    void adaptLogTrendRequiresBothDates() {
        assertThatThrownBy(() -> service.getAdaptLogTrend(7, "endless", null, "2026-12-02"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("startDate 和 endDate 必填，格式 yyyy-MM-dd");
    }

    private static UserModelAdaptLog adaptLog(Integer round, String afterDifficulty, int day) {
        UserModelAdaptLog log = new UserModelAdaptLog();
        log.setLogId(day * 10 + (round == null ? 0 : round));
        log.setUserId(7);
        log.setGameMode("endless");
        log.setRoundNum(round);
        log.setAfterDifficulty(afterDifficulty == null ? null : new BigDecimal(afterDifficulty));
        log.setLogTime(LocalDateTime.of(2026, 12, day, 10, 0));
        return log;
    }

    private static void assertPageMetadata(Map<String, Object> page, String itemsKey,
                                           long total, int pageNumber, int pageSize) {
        assertThat(page).containsKeys(itemsKey, "total", "page", "pageSize");
        assertThat(page.get("total")).isEqualTo(total);
        assertThat(page.get("page")).isEqualTo(pageNumber);
        assertThat(page.get("pageSize")).isEqualTo(pageSize);
    }
}
