package com.typinggame.game.domain.leaderboard.controller;

import com.typinggame.dto.leaderboard.LeaderboardDTO;
import com.typinggame.game.domain.leaderboard.service.LeaderboardService;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 开放读 API：排行榜（`/api/v1/open/leaderboard`）。
 *
 * <p>鉴权由网关 {@code OpenApiKeyFilter} 完成（X-API-Key + leaderboard:read scope），
 * 本服务只放行该前缀并复用 {@link LeaderboardService} 门面，避免开放链路旁路领域规则。
 * limit 强制收敛到 1–100，防止第三方无界拉取。
 */
@RestController
@RequestMapping("/api/v1/open/leaderboard")
public class OpenLeaderboardController {

    private static final int MAX_LIMIT = 100;

    private final LeaderboardService leaderboardService;

    public OpenLeaderboardController(LeaderboardService leaderboardService) {
        this.leaderboardService = leaderboardService;
    }

    @GetMapping
    public ResponseEntity<ResultMessage<List<LeaderboardDTO>>> getLeaderboard(
            @RequestParam(name = "mode", defaultValue = "endless") String mode,
            @RequestParam(name = "period", defaultValue = "total") String period,
            @RequestParam(name = "limit", defaultValue = "50") int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), MAX_LIMIT);
        return ResponseEntity.ok(ResultMessage.success(
                leaderboardService.getLeaderboardByPeriod(mode, period, safeLimit)));
    }
}
