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
}