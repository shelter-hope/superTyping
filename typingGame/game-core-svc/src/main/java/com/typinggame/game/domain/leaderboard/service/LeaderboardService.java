package com.typinggame.game.domain.leaderboard.service;

import com.typinggame.dto.leaderboard.LeaderboardDTO;
import com.typinggame.dto.user.UserProfileDTO;
import com.typinggame.game.domain.record.entity.GameRecord;
import java.util.List;

/**
 * 领域服务接口。
 */
public interface LeaderboardService {
    List<LeaderboardDTO> getGlobalLeaderboard(String mode, int limit);
    LeaderboardDTO getMyRank(Integer userId, String mode);
    List<LeaderboardDTO> getLeaderboardByPeriod(String mode, String period, int limit);
    List<LeaderboardDTO> searchLeaderboard(String keyword, String mode);
    LeaderboardDTO getUserDetails(Integer userId, String mode);

    /** 对局结算后同步用户在该模式的最佳成绩；低于既有最佳时不覆盖。 */
    void syncBestEntry(GameRecord record, UserProfileDTO user);
}
