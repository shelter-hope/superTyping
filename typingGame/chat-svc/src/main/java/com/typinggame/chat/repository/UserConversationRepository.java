package com.typinggame.chat.repository;

import com.typinggame.chat.entity.UserConversation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserConversationRepository extends JpaRepository<UserConversation, Integer>, JpaSpecificationExecutor<UserConversation> {
    List<UserConversation> findByUserId(Integer userId);
    Optional<UserConversation> findByUserIdAndTargetUserId(Integer userId, Integer targetUserId);
    Optional<UserConversation> findByIdAndUserId(Integer id, Integer userId);
    Optional<UserConversation> findByUserIdAndGroupId(Integer userId, Integer groupId);
    List<UserConversation> findByGroupId(Integer groupId);
    List<UserConversation> findByLastMessageIdIn(java.util.Collection<Integer> lastMessageIds);

    /** 账号注销：删除该用户名下全部会话。 */
    void deleteByUserId(Integer userId);

    /** 群解散：删除该群的全部成员会话。 */
    void deleteByGroupId(Integer groupId);

    /**
     * 保留期清理：消息删除前把会话的最近消息引用置空，避免会话列表读到已删除消息。
     */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update UserConversation c set c.lastMessageId = null, "
            + "c.lastMessageContent = null, c.lastMessageTime = null where c.lastMessageId in "
            + "(select m.id from FriendChatMessage m where m.sendTime < :cutoff)")
    int clearLastMessageRefsBefore(@org.springframework.data.repository.query.Param("cutoff") java.time.LocalDateTime cutoff);
}
