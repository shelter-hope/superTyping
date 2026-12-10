package com.typinggame.game.domain.stats.controller;

import com.typinggame.game.service.InternalAdminService;
import com.typinggame.vo.ResultMessage;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 统计域的 internal admin 端点：字符统计与按键混淆档案。
 * 路径与拆分前一致；新增统计域管理端点只改本类。仅集群内可达。
 */
@Tag(name = "internal", description = "服务间内部接口（网关对 /internal/ 返回 404）")
@RestController
@RequestMapping("/api/v1/internal/admin")
public class StatsInternalAdminController {

    private final InternalAdminService internalAdminService;

    public StatsInternalAdminController(InternalAdminService internalAdminService) {
        this.internalAdminService = internalAdminService;
    }

    @GetMapping("/character-stats")
    public ResponseEntity<ResultMessage<Map<String, Object>>> characterStats(@RequestParam(defaultValue = "1") int page,
                                                                             @RequestParam(defaultValue = "20") int pageSize,
                                                                             @RequestParam(required = false) Integer userId,
                                                                             @RequestParam(required = false) String charType,
                                                                             @RequestParam(required = false) String charValue) {
        return ok(internalAdminService.getCharacterStats(page, pageSize, userId, charType, charValue));
    }

    @GetMapping("/key-confusion")
    public ResponseEntity<ResultMessage<Map<String, Object>>> keyConfusion(@RequestParam Integer userId,
                                                                           @RequestParam(defaultValue = "20") int limit) {
        return ok(internalAdminService.getKeyConfusion(userId, limit));
    }

    private ResponseEntity<ResultMessage<Map<String, Object>>> ok(Map<String, Object> data) {
        return ResponseEntity.ok(ResultMessage.success(data));
    }
}
