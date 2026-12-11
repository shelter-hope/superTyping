package com.typinggame.game.domain.model.repository;

import com.typinggame.game.domain.model.entity.UserModelAdaptLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface UserModelAdaptLogRepository extends JpaRepository<UserModelAdaptLog, Integer>, JpaSpecificationExecutor<UserModelAdaptLog> {
    List<UserModelAdaptLog> findByLogTimeGreaterThanEqualAndLogTimeLessThan(LocalDateTime start, LocalDateTime end);

    /** 账号注销：删除该用户模型调优日志。 */
    void deleteByUserId(Integer userId);

    /** 保留期清理：统计早于截止时间的模型调优日志。 */
    long countByLogTimeBefore(LocalDateTime cutoff);

    /** 保留期清理：删除早于截止时间的模型调优日志（画像聚合值保留）。 */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from UserModelAdaptLog l where l.logTime < :cutoff")
    int deleteByLogTimeBefore(@org.springframework.data.repository.query.Param("cutoff") LocalDateTime cutoff);
}
