package com.typinggame.game.domain.leaderboard.controller;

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
 * 排行榜域的 internal admin 端点：排行榜条目查询与管理端对局概览。
 * 路径与拆分前一致；新增排行榜管理端点只改本类。仅集群内可达。
 */
@Tag(name = "internal", description = "服务间内部接口（网关对 /internal/ 返回 404）")
@RestController
@RequestMapping("/api/v1/internal/admin")
public class LeaderboardInternalAdminController {

    private final InternalAdminService internalAdminService;

    public LeaderboardInternalAdminController(InternalAdminService internalAdminService) {
        this.internalAdminService = internalAdminService;
    }

    @GetMapping("/leaderboard-entries")
    public ResponseEntity<ResultMessage<Map<String, Object>>> leaderboardEntries(@RequestParam(defaultValue = "1") int page,
                                                                                 @RequestParam(defaultValue = "20") int pageSize,
                                                                                 @RequestParam(required = false) Integer userId,
                                                                                 @RequestParam(required = false) String gameMode) {
        return ok(internalAdminService.getLeaderboardEntries(page, pageSize, userId, gameMode));
    }

    @GetMapping("/overview/games")
    public ResponseEntity<ResultMessage<Map<String, Object>>> overview() {
        return ok(internalAdminService.getOverview());
    }

    private ResponseEntity<ResultMessage<Map<String, Object>>> ok(Map<String, Object> data) {
        return ResponseEntity.ok(ResultMessage.success(data));
    }
}
