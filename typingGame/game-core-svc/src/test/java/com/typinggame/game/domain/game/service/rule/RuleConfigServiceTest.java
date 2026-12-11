package com.typinggame.game.domain.game.service.rule;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.game.domain.game.entity.GameRuleConfig;
import com.typinggame.game.domain.game.repository.GameRuleConfigRepository;
import com.typinggame.game.support.rule.RuleConfigInvalidationPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 规则版本/灰度/回滚护栏（T16）：发布转正、白名单优先、比例抽样、回滚与版本仿真。
 */
class RuleConfigServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final GameRuleConfigRepository repository = mock(GameRuleConfigRepository.class);
    private final RuleConfigInvalidationPublisher invalidationPublisher = mock(RuleConfigInvalidationPublisher.class);
    private RuleConfigService service;

    @BeforeEach
    void setUp() {
        service = new RuleConfigService(repository, objectMapper, invalidationPublisher);
    }

    @Test
    void publishPromotesTargetAndClearsGrayMarks() throws Exception {
        GameRuleConfig active = rule(1L, 1, "active", difficulty(0.9), 0, null);
        GameRuleConfig draft = rule(2L, 2, "draft", difficulty(0.5), 50, "7,9");
        when(repository.findByRuleKeyAndVersion("difficulty", 2)).thenReturn(Optional.of(draft));
        when(repository.findByRuleKeyOrderByVersionDesc("difficulty")).thenReturn(List.of(draft, active));
        when(repository.findFirstByRuleKeyAndStatusOrderByVersionDesc("difficulty", "active"))
                .thenReturn(Optional.of(draft));

        service.publish("difficulty", 2, 99);

        assertEquals("active", draft.getStatus());
        assertEquals("draft", active.getStatus());
        assertEquals(0, draft.getGrayPercent());
        assertNull(draft.getGrayUserIds());
        assertEquals(99, draft.getUpdateId());
        verify(invalidationPublisher).publish("difficulty");
    }

    @Test
    void rollbackRepublishesHistoricalVersion() throws Exception {
        GameRuleConfig historical = rule(1L, 1, "draft", difficulty(0.8), 0, null);
        GameRuleConfig active = rule(2L, 2, "active", difficulty(0.5), 0, null);
        when(repository.findByRuleKeyAndVersion("difficulty", 1)).thenReturn(Optional.of(historical));
        when(repository.findByRuleKeyOrderByVersionDesc("difficulty")).thenReturn(List.of(active, historical));
        when(repository.findFirstByRuleKeyAndStatusOrderByVersionDesc("difficulty", "active"))
                .thenReturn(Optional.of(historical));

        service.rollback("difficulty", 1, 42);

        assertEquals("active", historical.getStatus());
        assertEquals("draft", active.getStatus());
    }

    @Test
    void configureGrayStoresWhitelistAndClearsOtherCandidates() throws Exception {
        GameRuleConfig active = rule(1L, 1, "active", difficulty(0.9), 30, "1");
        GameRuleConfig draft = rule(2L, 2, "draft", difficulty(0.5), 0, null);
        when(repository.findByRuleKeyAndVersion("difficulty", 2)).thenReturn(Optional.of(draft));
        when(repository.findByRuleKeyOrderByVersionDesc("difficulty")).thenReturn(List.of(draft, active));

        Map<String, Object> view = service.configureGray("difficulty", 2, 20, List.of(7, 9));

        assertEquals(20, draft.getGrayPercent());
        assertEquals("7,9", draft.getGrayUserIds());
        assertEquals(0, active.getGrayPercent());
        assertNull(active.getGrayUserIds());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) view.get("grayVersions");
        assertEquals(1, rows.size());
        assertEquals(2, rows.get(0).get("version"));
    }

    @Test
    void configureGrayRejectsActiveVersionAndInvalidPercent() throws Exception {
        GameRuleConfig active = rule(1L, 1, "active", difficulty(0.9), 0, null);
        GameRuleConfig draft = rule(2L, 2, "draft", difficulty(0.5), 0, null);
        when(repository.findByRuleKeyAndVersion("difficulty", 1)).thenReturn(Optional.of(active));
        when(repository.findByRuleKeyAndVersion("difficulty", 2)).thenReturn(Optional.of(draft));

        assertThrows(IllegalArgumentException.class,
                () -> service.configureGray("difficulty", 1, 10, List.of()));
        assertThrows(IllegalArgumentException.class,
                () -> service.configureGray("difficulty", 2, 120, List.of()));
    }

    @Test
    void difficultyForPrefersWhitelistThenFallsBackToActive() throws Exception {
        GameRuleConfig active = rule(1L, 1, "active", difficulty(0.9), 0, null);
        GameRuleConfig gray = rule(2L, 2, "draft", difficulty(0.5), 0, "7");
        when(repository.findFirstByRuleKeyAndStatusOrderByVersionDesc("difficulty", "active"))
                .thenReturn(Optional.of(active));
        when(repository.findByRuleKeyOrderByVersionDesc("difficulty")).thenReturn(List.of(gray, active));

        assertEquals(0.5, service.difficultyFor(7).getTargetAccuracy());
        assertEquals(0.9, service.difficultyFor(8).getTargetAccuracy());
        assertEquals(0.9, service.difficultyFor(null).getTargetAccuracy());
        assertEquals(2, service.difficultyVersionFor(7));
        assertEquals(1, service.difficultyVersionFor(8));
    }

    @Test
    void difficultyForPercentHundredAppliesToEveryKnownUser() throws Exception {
        GameRuleConfig active = rule(1L, 1, "active", difficulty(0.9), 0, null);
        GameRuleConfig gray = rule(2L, 2, "draft", difficulty(0.4), 100, null);
        when(repository.findFirstByRuleKeyAndStatusOrderByVersionDesc("difficulty", "active"))
                .thenReturn(Optional.of(active));
        when(repository.findByRuleKeyOrderByVersionDesc("difficulty")).thenReturn(List.of(gray, active));

        assertEquals(0.4, service.difficultyFor(123).getTargetAccuracy());
        assertEquals(0.9, service.difficultyFor(null).getTargetAccuracy());
    }

    @Test
    void versionsExposeGrayFields() throws Exception {
        GameRuleConfig gray = rule(2L, 2, "draft", difficulty(0.5), 15, "3,4");
        when(repository.findByRuleKeyOrderByVersionDesc("difficulty")).thenReturn(List.of(gray));

        List<Map<String, Object>> versions = service.versions("difficulty");

        assertEquals(1, versions.size());
        assertEquals(15, versions.get(0).get("grayPercent"));
        assertEquals(List.of(3, 4), versions.get(0).get("grayUserIds"));
    }

    @Test
    void simulateVersionReturnsCandidateAndActiveVersion() throws Exception {
        GameRuleConfig historical = rule(3L, 3, "draft", difficulty(0.6), 0, null);
        when(repository.findByRuleKeyAndVersion("difficulty", 3)).thenReturn(Optional.of(historical));

        Map<String, Object> result = service.simulateVersion("difficulty", 3, List.of(0.8), List.of(30.0), 3);

        assertEquals(3, result.get("version"));
        assertEquals(0, result.get("activeVersion"));
        assertTrue(result.containsKey("curve"));
        assertThrows(IllegalArgumentException.class,
                () -> service.simulateVersion("genetic", 3, List.of(), List.of(), 3));
    }

    @Test
    void evictAllForcesReloadOnNextRead() throws Exception {
        GameRuleConfig active = rule(1L, 1, "active", difficulty(0.9), 0, null);
        when(repository.findFirstByRuleKeyAndStatusOrderByVersionDesc("difficulty", "active"))
                .thenReturn(Optional.of(active));

        service.difficultyFor(null);
        service.evict(RuleConfigInvalidationPublisher.ALL);
        service.difficultyFor(null);

        verify(repository, times(2)).findFirstByRuleKeyAndStatusOrderByVersionDesc("difficulty", "active");
    }

    @Test
    void evictIgnoresUnknownKey() {
        when(repository.findFirstByRuleKeyAndStatusOrderByVersionDesc("difficulty", "active"))
                .thenReturn(Optional.empty());

        service.difficultyFor(null);
        service.evict("unknown");
        service.difficultyFor(null);

        verify(repository, times(1)).findFirstByRuleKeyAndStatusOrderByVersionDesc("difficulty", "active");
    }

    @Test
    void refreshBroadcastsFullInvalidation() {
        when(repository.findFirstByRuleKeyAndStatusOrderByVersionDesc(anyString(), eq("active")))
                .thenReturn(Optional.empty());

        service.refresh();

        verify(invalidationPublisher).publish(RuleConfigInvalidationPublisher.ALL);
    }

    private String difficulty(double targetAccuracy) throws Exception {
        DifficultyRule rule = new DifficultyRule();
        rule.setTargetAccuracy(targetAccuracy);
        return objectMapper.writeValueAsString(rule);
    }

    private static GameRuleConfig rule(Long id, int version, String status, String payload,
                                       int grayPercent, String grayUserIds) {
        GameRuleConfig config = new GameRuleConfig();
        config.setId(id);
        config.setRuleKey("difficulty");
        config.setVersion(version);
        config.setStatus(status);
        config.setPayload(payload);
        config.setGrayPercent(grayPercent);
        config.setGrayUserIds(grayUserIds);
        return config;
    }
}
