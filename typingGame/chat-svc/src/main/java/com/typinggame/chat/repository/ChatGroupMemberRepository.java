package com.typinggame.chat.repository;

import com.typinggame.chat.entity.ChatGroupMember;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ChatGroupMemberRepository extends JpaRepository<ChatGroupMember, Integer> {
    List<ChatGroupMember> findByGroupIdOrderByRoleAscJoinTimeAsc(Integer groupId);
    List<ChatGroupMember> findByUserId(Integer userId);
    List<ChatGroupMember> findByGroupIdIn(Collection<Integer> groupIds);
    Optional<ChatGroupMember> findByGroupIdAndUserId(Integer groupId, Integer userId);
    long countByGroupId(Integer groupId);
    long countByGroupIdAndIsMuted(Integer groupId, Boolean isMuted);

    /** 批量统计各群成员数，避免逐群 count 的 N+1。 */
    @Query("select m.groupId as groupId, count(m) as total from ChatGroupMember m where m.groupId in :groupIds group by m.groupId")
    List<GroupCountProjection> countByGroupIdIn(@Param("groupIds") Collection<Integer> groupIds);

    /** 账号注销：移除该用户全部群成员关系。 */
    void deleteByUserId(Integer userId);

    /** 群解散：移除该群全部成员。 */
    void deleteByGroupId(Integer groupId);

    /** 成员数统计投影：groupId → total。 */
    interface GroupCountProjection {
        Integer getGroupId();
        long getTotal();
    }
}
