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
}