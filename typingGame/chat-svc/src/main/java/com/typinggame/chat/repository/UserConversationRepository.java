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
}
