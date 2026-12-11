package com.typinggame.admin.repository;

import com.typinggame.admin.entity.AdminOperationLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AdminOperationLogRepository extends JpaRepository<AdminOperationLog, Long>, JpaSpecificationExecutor<AdminOperationLog> {

    /**
     * 账号注销：审计记录按合规要求保留，仅把操作人匿名化（operator_id 置空），
     * 保留操作时间、路径、结果等最小审计要素。
     */
    @Modifying
    @Query("update AdminOperationLog l set l.operatorId = null where l.operatorId = :userId")
    int anonymizeByOperatorId(@Param("userId") Integer userId);

    /** 保留期清理：统计早于截止时间的操作日志。 */
    long countByCreateTimeBefore(java.time.LocalDateTime cutoff);

    /** 保留期清理：删除早于截止时间的操作日志（合规保留期后允许清除）。 */
    @Modifying
    @Query("delete from AdminOperationLog l where l.createTime < :cutoff")
    int deleteByCreateTimeBefore(@Param("cutoff") java.time.LocalDateTime cutoff);
}
