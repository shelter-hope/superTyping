package com.typinggame.user.repository;

import com.typinggame.user.entity.FriendRelation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FriendRelationRepository extends JpaRepository<FriendRelation, Integer>, JpaSpecificationExecutor<FriendRelation> {

    @Query("""
            select f from FriendRelation f
            where f.relationStatus = :status
              and (f.userId = :userId or f.friendUserId = :userId)
            """)
    List<FriendRelation> findInvolving(@Param("userId") Integer userId, @Param("status") Integer status);

    @Query("""
            select case when f.userId = :userId then f.friendUserId else f.userId end
            from FriendRelation f
            where f.relationStatus = :accepted
              and (f.userId = :userId or f.friendUserId = :userId)
            """)
    List<Integer> findFriendIdsByStatus(@Param("userId") Integer userId, @Param("accepted") Integer accepted);

    Optional<FriendRelation> findByUserIdAndFriendUserIdOrUserIdAndFriendUserId(Integer userId1, Integer userId2, Integer userId3, Integer userId4);

    List<FriendRelation> findByFriendUserIdAndRelationStatus(Integer userId, Integer relationStatus);

    /** 账号注销：删除该用户作为任意一方的全部好友关系（申请中/已同意/拉黑/拒绝）。 */
    void deleteByUserIdOrFriendUserId(Integer userId, Integer friendUserId);
}