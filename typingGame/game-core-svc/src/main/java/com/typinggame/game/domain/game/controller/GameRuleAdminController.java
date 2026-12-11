package com.typinggame.game.domain.game.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.game.domain.game.service.rule.DifficultyRule;
import com.typinggame.game.domain.game.service.rule.RuleConfigService;
import com.typinggame.game.domain.game.service.rule.RuleValidator;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 难度/字符/移动规则内部管理 API（/internal/admin/game-rules）。
 * 仅集群内可达；负责规则读写与校验预览，出站为 Map/规则 DTO。
 */
@RestController
@RequestMapping("/api/v1/internal/admin/game-rules")
public class GameRuleAdminController {
    private final RuleConfigService ruleConfigService;
    private final ObjectMapper objectMapper;

    public GameRuleAdminController(RuleConfigService ruleConfigService, ObjectMapper objectMapper) {
        this.ruleConfigService = ruleConfigService;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/{key}")
    public ResponseEntity<ResultMessage<Map<String, Object>>> active(@PathVariable String key) {
        return ResponseEntity.ok(ResultMessage.success(ruleConfigService.activeView(key)));
    }

    @PutMapping("/{key}")
    public ResponseEntity<ResultMessage<Map<String, Object>>> draft(@PathVariable String key, @RequestBody Map<String, Object> body) {
        Object payload = body.containsKey("payload") ? body.get("payload") : body;
        return ResponseEntity.ok(ResultMessage.success(ruleConfigService.saveDraft(key, payload, null)));
    }

    @PostMapping("/{key}/publish")
    public ResponseEntity<ResultMessage<Map<String, Object>>> publish(@PathVariable String key, @RequestBody Map<String, Object> body) {
        int version = ((Number) body.get("version")).intValue();
        return ResponseEntity.ok(ResultMessage.success(ruleConfigService.publish(key, version, null)));
    }

    @GetMapping("/{key}/versions")
    public ResponseEntity<ResultMessage<List<Map<String, Object>>>> versions(@PathVariable String key) {
        return ResponseEntity.ok(ResultMessage.success(ruleConfigService.versions(key)));
    }

    /** 显式回滚：把指定历史版本重新发布为 active；与 publish 的审计日志区分。 */
    @PostMapping("/{key}/rollback")
    public ResponseEntity<ResultMessage<Map<String, Object>>> rollback(
            @PathVariable String key, @RequestBody Map<String, Object> body) {
        int version = ((Number) body.get("version")).intValue();
        return ResponseEntity.ok(ResultMessage.success(ruleConfigService.rollback(key, version, null)));
    }

    /** 为草稿版本配置灰度比例与白名单；percent=0 且白名单为空等价于关闭灰度。 */
    @PutMapping("/{key}/gray")
    public ResponseEntity<ResultMessage<Map<String, Object>>> gray(
            @PathVariable String key, @RequestBody Map<String, Object> body) {
        int version = ((Number) body.get("version")).intValue();
        Integer percent = body.get("percent") instanceof Number number ? number.intValue() : 0;
        return ResponseEntity.ok(ResultMessage.success(
                ruleConfigService.configureGray(key, version, percent, parseUserIds(body.get("userIds")))));
    }

    @DeleteMapping("/{key}/gray")
    public ResponseEntity<ResultMessage<Map<String, Object>>> clearGray(@PathVariable String key) {
        return ResponseEntity.ok(ResultMessage.success(ruleConfigService.clearGray(key)));
    }

    @PostMapping("/simulate")
    public ResponseEntity<ResultMessage<Map<String, Object>>> simulate(@RequestBody Map<String, Object> body) {
        List<?> accuracies = body.get("accuracies") instanceof List<?> list ? list : List.of();
        List<?> speeds = body.get("speeds") instanceof List<?> list ? list : List.of();
        int rounds = body.get("rounds") instanceof Number number ? number.intValue() : 8;
        if (body.get("version") instanceof Number number) {
            String key = body.get("key") instanceof String text ? text : RuleConfigService.DIFFICULTY;
            return ResponseEntity.ok(ResultMessage.success(
                    ruleConfigService.simulateVersion(key, number.intValue(), accuracies, speeds, rounds)));
        }
        if (body.get("payload") instanceof Map<?, ?> payload && !payload.isEmpty()) {
            DifficultyRule candidate = objectMapper.convertValue(payload, DifficultyRule.class);
            RuleValidator.validateDifficulty(candidate);
            return ResponseEntity.ok(ResultMessage.success(
                    ruleConfigService.simulate(candidate, accuracies, speeds, rounds)));
        }
        return ResponseEntity.ok(ResultMessage.success(ruleConfigService.simulate(accuracies, speeds, rounds)));
    }

    private static List<Integer> parseUserIds(Object raw) {
        List<Integer> result = new ArrayList<>();
        if (raw instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Number number) {
                    result.add(number.intValue());
                } else if (item instanceof String text) {
                    result.addAll(parseCsv(text));
                }
            }
        } else if (raw instanceof String text) {
            result.addAll(parseCsv(text));
        }
        return result;
    }

    private static List<Integer> parseCsv(String text) {
        List<Integer> result = new ArrayList<>();
        for (String part : text.split(",")) {
            try {
                result.add(Integer.parseInt(part.trim()));
            } catch (NumberFormatException ignored) {
                // 管理端输入容错：跳过非法片段
            }
        }
        return result;
    }
}
