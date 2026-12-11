package com.typinggame.chat.repository;

import com.typinggame.chat.entity.SystemNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface SystemNotificationRepository extends JpaRepository<SystemNotification, Integer>, JpaSpecificationExecutor<SystemNotification> {
    List<SystemNotification> findByUserIdOrderBySendTimeDesc(Integer userId);

    Optional<SystemNotification> findByIdAndUserId(Integer id, Integer userId);

    long countByUserIdAndIsRead(Integer userId, Boolean isRead);

    /** 通知中心「全部已读」：按用户批量置读，避免逐条 save 造成 N 次更新。 */
    @Modifying
    @Query("UPDATE SystemNotification n SET n.isRead = true, n.readTime = :readTime "
            + "WHERE n.userId = :userId AND n.isRead = false")
    int markAllRead(@Param("userId") Integer userId, @Param("readTime") LocalDateTime readTime);

    /** 账号注销：删除该用户全部通知（含已读记录）。 */
    void deleteByUserId(Integer userId);

    /** 保留期清理：删除早于截止时间创建的通知。 */
    void deleteByCreateTimeBefore(java.time.LocalDateTime cutoff);

    /** 保留期清理：统计早于截止时间创建的通知数。 */
    long countByCreateTimeBefore(java.time.LocalDateTime cutoff);
}
