package com.typinggame.game.domain.leaderboard.repository;

import com.typinggame.game.domain.leaderboard.entity.LeaderboardEntry;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface GameLeaderboardEntryRepository extends JpaRepository<LeaderboardEntry, Integer>, JpaSpecificationExecutor<LeaderboardEntry> {
    List<LeaderboardEntry> findByUserIdAndGameMode(Integer userId, String gameMode);

    List<LeaderboardEntry> findByGameModeOrderByTotalScoreDesc(String gameMode, Pageable pageable);

    List<LeaderboardEntry> findByGameModeInOrderByTotalScoreDesc(List<String> gameModes, Pageable pageable);

    /** 账号注销：删除该用户排行榜条目（昵称/头像等展示字段随之清除）。 */
    void deleteByUserId(Integer userId);
}
