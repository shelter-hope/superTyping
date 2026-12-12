package com.typinggame.game.domain.game.service.admin;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.typinggame.common.exception.BusinessException;
import com.typinggame.game.domain.game.repository.SystemParamRepository;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 后台遗留规则项的只读视图。
 *
 * <p>system_params 中的 admin.character_rules / admin.movement_rules / admin.difficulty_params
 * 已不被玩法读取，写入入口随之废弃：难度参数走「规则引擎」版本发布，速度/长度边界在
 * system_monster_commo_configs，字符类型由玩家准备页自选。保留 GET 仅供后台只读核对历史值。
 */
@Service
public class RuleAdminService {
    static final Map<String, String> RULE_PARAMS = Map.of(
            "character-rules", "admin.character_rules",
            "movement-rules", "admin.movement_rules",
            "difficulty-params", "admin.difficulty_params");

    /** 废弃后的替代入口，用于 409 响应直接告诉调用方去哪里改。 */
    private static final Map<String, String> RULE_REPLACEMENTS = Map.of(
            "character-rules", "字符类型由玩家在准备页自选并保存为个人配置，后台不再提供写入",
            "movement-rules", "速度/长度边界请到「怪物配置 · 公共配置」修改",
            "difficulty-params", "难度参数请到「规则引擎」修改并发布版本");

    private static final Map<String, Map<String, Object>> RULE_DEFAULTS = Map.of(
            "character-rules", Map.of("charTypes", List.of("lower", "upper", "number", "punct")),
            "movement-rules", Map.of("minSpeed", 0.8, "maxSpeed", 3.0),
            "difficulty-params", Map.of("minDifficulty", 0.0, "maxDifficulty", 1.0));

    private final SystemParamRepository systemParamRepository;
    private final ObjectMapper objectMapper;

    public RuleAdminService(SystemParamRepository systemParamRepository, ObjectMapper objectMapper) {
        this.systemParamRepository = systemParamRepository;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> getRules(String ruleKey) {
        String paramName = ruleParam(ruleKey);
        return systemParamRepository.findByParamName(paramName)
                .map(p -> readJsonMap(p.getParamValue()))
                .orElseGet(() -> new LinkedHashMap<>(RULE_DEFAULTS.get(ruleKey)));
    }

    /**
     * 写入已废弃，固定返回 409 并提示替代入口；保留方法签名以维持接口契约（只读兼容期）。
     */
    public Map<String, Object> saveRules(String ruleKey, Map<String, Object> rules) {
        ruleParam(ruleKey);
        throw new BusinessException(409, "配置项已废弃：" + RULE_REPLACEMENTS.get(ruleKey));
    }

    private String ruleParam(String ruleKey) {
        String paramName = RULE_PARAMS.get(ruleKey);
        if (paramName == null) throw BusinessException.notFound("未知配置项: " + ruleKey);
        return paramName;
    }

    private Map<String, Object> readJsonMap(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<LinkedHashMap<String, Object>>() { });
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("system_params 中的配置不是合法 JSON", e);
        }
    }
}
