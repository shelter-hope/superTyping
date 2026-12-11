package com.typinggame.ai.repository;

import com.typinggame.ai.entity.AiConversation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AiConversationRepository extends JpaRepository<AiConversation, Integer>, JpaSpecificationExecutor<AiConversation> {
    Optional<AiConversation> findFirstByUserIdAndAiRobotIdAndConversationTitleOrderByUpdateTimeDesc(
            Integer userId, Integer aiRobotId, String conversationTitle);

    /** 会话列表分页：置顶优先，再按最近消息时间倒序（IM 习惯排序）。 */
    Page<AiConversation> findByUserIdOrderByIsTopDescLastMessageTimeDesc(Integer userId, Pageable pageable);

    /** 归属校验专用：会话不存在或不属于当前用户时返回空，由服务层统一抛 404（防越权）。 */
    Optional<AiConversation> findByIdAndUserId(Integer id, Integer userId);

    /** 账号注销：删除该用户全部 AI 会话（须先清理消息，避免外键悬挂）。 */
    void deleteByUserId(Integer userId);

    /** 保留期清理：统计最后活动时间早于截止时间的会话数。 */
    long countByUpdateTimeBefore(java.util.Date cutoff);

    /** 保留期清理：删除最后活动时间早于截止时间的会话（消息由消息仓储先行删除）。 */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from AiConversation c where c.updateTime < :cutoff")
    int deleteByUpdateTimeBefore(@org.springframework.data.repository.query.Param("cutoff") java.util.Date cutoff);
}