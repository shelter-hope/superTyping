package com.typinggame.game.domain.game.controller;

import com.typinggame.game.service.InternalAdminService;
import com.typinggame.vo.ResultMessage;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 对局配置域的 internal admin 端点：怪物配置、模式配置、用户级配置、规则与配置模板。
 * 路径与拆分前一致；新增配置类管理端点只改本类。仅集群内可达。
 */
@Tag(name = "internal", description = "服务间内部接口（网关对 /internal/ 返回 404）")
@RestController
@RequestMapping("/api/v1/internal/admin")
public class GameConfigInternalAdminController {

    private final InternalAdminService internalAdminService;

    public GameConfigInternalAdminController(InternalAdminService internalAdminService) {
        this.internalAdminService = internalAdminService;
    }

    @GetMapping("/system-monster-type-configs")
    public ResponseEntity<ResultMessage<List<Map<String, Object>>>> monsterTypes() {
        return ResponseEntity.ok(ResultMessage.success(internalAdminService.getSystemMonsterTypeConfigs()));
    }

    @GetMapping("/system-monster-common-configs")
    public ResponseEntity<ResultMessage<List<Map<String, Object>>>> monsterCommons() {
        return ResponseEntity.ok(ResultMessage.success(internalAdminService.getSystemMonsterCommonConfigs()));
    }

    @GetMapping("/monster-configs")
    public ResponseEntity<ResultMessage<List<Map<String, Object>>>> monsterConfigs() {
        return ResponseEntity.ok(ResultMessage.success(internalAdminService.getMonsterConfigs()));
    }

    @PatchMapping("/monster-configs/{type}")
    public ResponseEntity<ResultMessage<Void>> updateMonsterConfig(@PathVariable String type,
                                                                   @RequestBody Map<String, Object> body) {
        internalAdminService.updateMonsterConfig(type, body);
        return ResponseEntity.ok(ResultMessage.success());
    }

    @PatchMapping("/system-monster-type-configs/{id}")
    public ResponseEntity<ResultMessage<Void>> updateMonsterType(@PathVariable Integer id,
                                                                 @RequestBody Map<String, Object> body) {
        return internalAdminService.updateMonsterTypeConfig(id, body)
                ? ResponseEntity.ok(ResultMessage.success())
                : ResponseEntity.badRequest().body(ResultMessage.error("数据不存在"));
    }

    @PatchMapping("/system-monster-common-configs/{id}")
    public ResponseEntity<ResultMessage<Void>> updateMonsterCommon(@PathVariable Integer id,
                                                                   @RequestBody Map<String, Object> body) {
        return internalAdminService.updateMonsterCommonConfig(id, body)
                ? ResponseEntity.ok(ResultMessage.success())
                : ResponseEntity.badRequest().body(ResultMessage.error("数据不存在"));
    }

    @GetMapping("/game-mode-configs")
    public ResponseEntity<ResultMessage<Map<String, Object>>> gameModeConfigs(@RequestParam(defaultValue = "1") int page,
                                                                              @RequestParam(defaultValue = "20") int pageSize) {
        return ok(internalAdminService.getGameModeConfigs(page, pageSize));
    }

    @PatchMapping("/game-mode-configs/{id}")
    public ResponseEntity<ResultMessage<Void>> updateGameModeConfig(@PathVariable Integer id,
                                                                    @RequestBody Map<String, Object> body) {
        internalAdminService.updateGameModeConfig(id, body);
        return ResponseEntity.ok(ResultMessage.success());
    }

    @GetMapping("/user-game-mode-configs")
    public ResponseEntity<ResultMessage<Map<String, Object>>> userGameModeConfigs(@RequestParam(defaultValue = "1") int page,
                                                                                  @RequestParam(defaultValue = "20") int pageSize,
                                                                                  @RequestParam(required = false) Integer userId,
                                                                                  @RequestParam(required = false) String modeName) {
        return ok(internalAdminService.getUserGameModeConfigs(page, pageSize, userId, modeName));
    }

    @GetMapping("/user-monster-configs")
    public ResponseEntity<ResultMessage<Map<String, Object>>> userMonsterConfigs(@RequestParam(defaultValue = "1") int page,
                                                                                 @RequestParam(defaultValue = "20") int pageSize,
                                                                                 @RequestParam(required = false) Integer userId,
                                                                                 @RequestParam(required = false) String type) {
        return ok(internalAdminService.getUserMonsterConfigs(page, pageSize, userId, type));
    }

    @GetMapping({"/character-rules", "/movement-rules", "/difficulty-params"})
    public ResponseEntity<ResultMessage<Map<String, Object>>> rules(HttpServletRequest request) {
        return ok(internalAdminService.getRules(ruleKey(request)));
    }

    @PatchMapping({"/character-rules", "/movement-rules", "/difficulty-params"})
    public ResponseEntity<ResultMessage<Boolean>> saveRules(HttpServletRequest request,
                                                            @RequestBody Map<String, Object> body) {
        internalAdminService.saveRules(ruleKey(request), body);
        return ResponseEntity.ok(ResultMessage.success(true));
    }

    @GetMapping("/config-templates")
    public ResponseEntity<ResultMessage<List<Map<String, Object>>>> templates() {
        return ResponseEntity.ok(ResultMessage.success(internalAdminService.getConfigTemplates()));
    }

    @GetMapping("/config-templates/{id}")
    public ResponseEntity<ResultMessage<Map<String, Object>>> template(@PathVariable Integer id) {
        return ok(internalAdminService.getConfigTemplate(id));
    }

    @PostMapping("/config-templates")
    public ResponseEntity<ResultMessage<Boolean>> saveTemplate(@RequestBody Map<String, Object> body,
                                                               Authentication authentication) {
        Object name = body.get("name");
        internalAdminService.saveConfigTemplate(name == null ? null : name.toString(), body.get("config"),
                operatorId(authentication));
        return ResponseEntity.ok(ResultMessage.success(true));
    }

    @DeleteMapping("/config-templates/{id}")
    public ResponseEntity<ResultMessage<Void>> deleteTemplate(@PathVariable Integer id) {
        internalAdminService.deleteConfigTemplate(id);
        return ResponseEntity.ok(ResultMessage.success());
    }

    private static String ruleKey(HttpServletRequest request) {
        String uri = request.getRequestURI();
        return uri.substring(uri.lastIndexOf('/') + 1);
    }

    private static Integer operatorId(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        try {
            return Integer.parseInt(authentication.getName());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private ResponseEntity<ResultMessage<Map<String, Object>>> ok(Map<String, Object> data) {
        return ResponseEntity.ok(ResultMessage.success(data));
    }
}
