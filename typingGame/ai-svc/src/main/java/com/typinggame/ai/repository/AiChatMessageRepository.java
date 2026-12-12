package com.typinggame.ai.repository;

import com.typinggame.ai.entity.AiChatMessage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AiChatMessageRepository extends JpaRepository<AiChatMessage, Integer>, JpaSpecificationExecutor<AiChatMessage> {
    List<AiChatMessage> findByConversation_IdOrderBySendTimeDesc(Integer conversationId, Pageable pageable);

    /** 历史消息分页变体（find...By 前缀形式）：带总数，支撑公开端点 items+total 分页契约。 */
    Page<AiChatMessage> findPageByConversation_IdOrderBySendTimeDesc(Integer conversationId, Pageable pageable);

    /** 账号注销：删除该用户全部 AI 对话消息。 */
    void deleteByUserId(Integer userId);

    /** 单会话删除：先清消息再删会话，避免外键悬挂（按会话归属校验后调用）。 */
    long deleteByConversation_Id(Integer conversationId);

    /** 保留期清理：统计早于截止时间的会话下消息数。 */
    long countByConversation_UpdateTimeBefore(java.util.Date cutoff);

    /** 保留期清理：删除早于截止时间的会话下消息。 */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from AiChatMessage m where m.conversation.id in "
            + "(select c.id from AiConversation c where c.updateTime < :cutoff)")
    int deleteByConversationUpdateTimeBefore(@org.springframework.data.repository.query.Param("cutoff") java.util.Date cutoff);
}