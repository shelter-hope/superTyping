package com.typinggame.game.domain.leaderboard.controller;

import com.typinggame.game.domain.leaderboard.service.LeaderboardService;
import com.typinggame.dto.leaderboard.LeaderboardDTO;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 排行榜公开 API：按模式查询榜单条目。
 * 需登录；出站 LeaderboardDTO，业务在 LeaderboardService。
 */
@RestController
@RequestMapping("/api/v1/leaderboard")
public class LeaderboardController {

    private final LeaderboardService leaderboardService;

    public LeaderboardController(LeaderboardService leaderboardService) {
        this.leaderboardService = leaderboardService;
    }

    @GetMapping
    public ResponseEntity<ResultMessage<List<LeaderboardDTO>>> getLeaderboard(
            @RequestParam(name = "mode", defaultValue = "endless") String mode,
            @RequestParam(name = "limit", defaultValue = "50") int limit) {
        List<LeaderboardDTO> leaderboard = leaderboardService.getGlobalLeaderboard(mode, limit);
        return ResponseEntity.ok(ResultMessage.success(leaderboard));
    }

    @GetMapping("/my-rank")
    public ResponseEntity<ResultMessage<LeaderboardDTO>> getMyRank(
            @RequestParam(name = "mode", defaultValue = "endless") String mode) {
        Integer userId = getCurrentUserId();
        LeaderboardDTO myRank = leaderboardService.getMyRank(userId, mode);
        return ResponseEntity.ok(ResultMessage.success(myRank));
    }

    @GetMapping("/period")
    public ResponseEntity<ResultMessage<List<LeaderboardDTO>>> getLeaderboardByPeriod(
            @RequestParam(name = "mode", defaultValue = "endless") String mode,
            @RequestParam(name = "period", defaultValue = "total") String period,
            @RequestParam(name = "limit", defaultValue = "50") int limit) {
        return ResponseEntity.ok(ResultMessage.success(leaderboardService.getLeaderboardByPeriod(mode, period, limit)));
    }

    @GetMapping("/search")
    public ResponseEntity<ResultMessage<List<LeaderboardDTO>>> searchLeaderboard(
            @RequestParam(name = "keyword") String keyword,
            @RequestParam(name = "mode", defaultValue = "endless") String mode) {
        return ResponseEntity.ok(ResultMessage.success(leaderboardService.searchLeaderboard(keyword, mode)));
    }

    @GetMapping("/details")
    public ResponseEntity<ResultMessage<LeaderboardDTO>> getDetails(
            @RequestParam(name = "userId") Integer userId,
            @RequestParam(name = "mode", defaultValue = "endless") String mode) {
        return ResponseEntity.ok(ResultMessage.success(leaderboardService.getUserDetails(userId, mode)));
    }

    private Integer getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return Integer.parseInt(authentication.getName());
    }
}
