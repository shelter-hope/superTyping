package com.typinggame.game.domain.game.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.game.domain.game.service.rule.DifficultyRule;
import com.typinggame.game.domain.game.service.rule.RuleConfigService;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 规则内部管理入口契约：请求体解析（payload 包裹、灰度白名单、仿真三形态）与参数透传。
 * 仅测控制器编排，规则校验/落库行为由 RuleConfigServiceTest 覆盖。
 */
class GameRuleAdminControllerTest {

    private final RuleConfigService ruleConfigService = mock(RuleConfigService.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private GameRuleAdminController controller;

    @BeforeEach
    void setUp() {
        controller = new GameRuleAdminController(ruleConfigService, objectMapper);
    }

    @Test
    void activeReturnsServiceView() {
        Map<String, Object> view = Map.of("ruleKey", "difficulty", "version", 2, "status", "active");
        when(ruleConfigService.activeView("difficulty")).thenReturn(view);

        ResponseEntity<ResultMessage<Map<String, Object>>> response = controller.active("difficulty");

        assertEquals(view, response.getBody().getData());
    }

    @Test
    void draftUnwrapsNestedPayload() {
        when(ruleConfigService.saveDraft(eq("difficulty"), any(), isNull())).thenReturn(Map.of("version", 3));

        controller.draft("difficulty", Map.of("payload", Map.of("targetAccuracy", 0.9)));

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(ruleConfigService).saveDraft(eq("difficulty"), payload.capture(), isNull());
        // 显式包裹 payload 时只透传内层内容，避免把管理端外壳字段写进规则
        assertEquals(Map.of("targetAccuracy", 0.9), payload.getValue());
    }

    @Test
    void draftUsesBodyWhenPayloadMissing() {
        when(ruleConfigService.saveDraft(eq("genetic"), any(), isNull())).thenReturn(Map.of("version", 1));
        Map<String, Object> body = Map.of("inRoundMutationRate", 0.2);

        controller.draft("genetic", body);

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(ruleConfigService).saveDraft(eq("genetic"), payload.capture(), isNull());
        assertEquals(body, payload.getValue());
    }

    @Test
    void publishAndRollbackForwardVersion() {
        when(ruleConfigService.publish("difficulty", 3, null)).thenReturn(Map.of("version", 3));
        when(ruleConfigService.rollback("difficulty", 1, null)).thenReturn(Map.of("version", 1));

        assertEquals(3, controller.publish("difficulty", Map.of("version", 3)).getBody().getData().get("version"));
        assertEquals(1, controller.rollback("difficulty", Map.of("version", 1)).getBody().getData().get("version"));
    }

    @Test
    void versionsPassesThrough() {
        when(ruleConfigService.versions("difficulty")).thenReturn(List.of(Map.of("version", 1)));

        assertEquals(1, controller.versions("difficulty").getBody().getData().size());
    }

    @Test
    @SuppressWarnings("unchecked")
    void grayParsesMixedUserIdEntriesAndPercent() {
        when(ruleConfigService.configureGray(eq("difficulty"), eq(2), eq(30), anyList()))
                .thenReturn(Map.of("ruleKey", "difficulty"));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("version", 2);
        body.put("percent", 30);
        // 管理端历史输入既有数字数组，也有逗号串；非法片段跳过而不是整体失败
        body.put("userIds", List.of(7, "10,11", "bad"));

        controller.gray("difficulty", body);

        ArgumentCaptor<List<Integer>> userIds = ArgumentCaptor.forClass(List.class);
        verify(ruleConfigService).configureGray(eq("difficulty"), eq(2), eq(30), userIds.capture());
        assertEquals(List.of(7, 10, 11), userIds.getValue());
    }

    @Test
    void grayDefaultsPercentWhenAbsentAndAcceptsCsvString() {
        when(ruleConfigService.configureGray(eq("difficulty"), eq(2), eq(0), anyList()))
                .thenReturn(Map.of("ruleKey", "difficulty"));

        controller.gray("difficulty", Map.of("version", 2, "userIds", "5, 6"));

        verify(ruleConfigService).configureGray("difficulty", 2, 0, List.of(5, 6));
    }

    @Test
    void clearGrayDelegates() {
        when(ruleConfigService.clearGray("difficulty")).thenReturn(Map.of("grayVersions", List.of()));

        controller.clearGray("difficulty");

        verify(ruleConfigService).clearGray("difficulty");
    }

    @Test
    void simulateByVersionUsesRequestedKey() {
        List<?> accuracies = List.of(0.8, 0.9);
        List<?> speeds = List.of(100.0);
        when(ruleConfigService.simulateVersion("difficulty", 3, accuracies, speeds, 4))
                .thenReturn(Map.of("version", 3));

        controller.simulate(Map.of("version", 3, "key", "difficulty",
                "accuracies", accuracies, "speeds", speeds, "rounds", 4));

        verify(ruleConfigService).simulateVersion("difficulty", 3, accuracies, speeds, 4);
    }

    @Test
    void simulateByVersionFallsBackToDifficultyKey() {
        when(ruleConfigService.simulateVersion(eq("difficulty"), eq(3), anyList(), anyList(), eq(8)))
                .thenReturn(Map.of("version", 3));

        controller.simulate(Map.of("version", 3));

        verify(ruleConfigService).simulateVersion("difficulty", 3, List.of(), List.of(), 8);
    }

    @Test
    void simulateCandidatePayloadValidatesBeforeDelegating() {
        when(ruleConfigService.simulate(any(DifficultyRule.class), anyList(), anyList(), eq(2)))
                .thenReturn(Map.of("rounds", 2));

        controller.simulate(Map.of("payload", Map.of("targetAccuracy", 0.9), "rounds", 2));

        ArgumentCaptor<DifficultyRule> rule = ArgumentCaptor.forClass(DifficultyRule.class);
        verify(ruleConfigService).simulate(rule.capture(), anyList(), anyList(), eq(2));
        assertEquals(0.9, rule.getValue().getTargetAccuracy());
    }

    @Test
    void simulateRejectsInvalidCandidatePayload() {
        // weightAccuracy 单独改为 0.5 后权重和为 0.5，校验层必须拦截而不是落库或仿真
        assertThrows(IllegalArgumentException.class, () -> controller.simulate(
                Map.of("payload", Map.of("weightAccuracy", 0.5))));
        verifyNoInteractions(ruleConfigService);
    }

    @Test
    void simulateFallsBackToActiveRule() {
        when(ruleConfigService.simulate(anyList(), anyList(), eq(8))).thenReturn(Map.of("rounds", 8));

        controller.simulate(Map.of());

        verify(ruleConfigService).simulate(List.of(), List.of(), 8);
    }
}
