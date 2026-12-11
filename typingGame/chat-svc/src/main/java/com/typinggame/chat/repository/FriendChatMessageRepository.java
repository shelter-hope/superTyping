package com.typinggame.chat.repository;

import com.typinggame.chat.entity.FriendChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FriendChatMessageRepository extends JpaRepository<FriendChatMessage, Integer>, JpaSpecificationExecutor<FriendChatMessage> {
    List<FriendChatMessage> findByConversationIdOrderBySendTimeDesc(Integer conversationId, Pageable pageable);
    List<FriendChatMessage> findByReceiverIdAndReadStatus(Integer receiverId, Integer readStatus);
    List<FriendChatMessage> findByReceiverIdAndMessageTypeOrderBySendTimeDesc(Integer receiverId, Integer messageType);
    int countByConversationIdAndReceiverIdAndReadStatus(Integer conversationId, Integer receiverId, Integer readStatus);
    int countByReceiverIdAndReadStatus(Integer receiverId, Integer readStatus);
    Optional<FriendChatMessage> findByIdAndReceiverId(Integer id, Integer receiverId);
    Optional<FriendChatMessage> findFirstBySenderIdAndClientMsgId(Integer senderId, String clientMsgId);
    List<FriendChatMessage> findBySenderIdAndClientMsgId(Integer senderId, String clientMsgId);
    List<FriendChatMessage> findBySenderIdAndReceiverIdAndMessageContent(Integer senderId, Integer receiverId, String messageContent);
    boolean existsByMessageContentAndMessageTypeAndSenderId(String messageContent, Integer messageType, Integer senderId);
    boolean existsByMessageContentAndMessageTypeAndReceiverId(String messageContent, Integer messageType, Integer receiverId);
    List<FriendChatMessage> findByConversationIdAndIdLessThanOrderByIdDesc(Integer conversationId, Integer beforeId, Pageable pageable);
    /** 消息定位（around）：取锚点消息之后的上限条数，与 before 接口拼出完整上下文窗口。 */
    List<FriendChatMessage> findByConversationIdAndIdGreaterThanOrderByIdAsc(Integer conversationId, Integer afterId, Pageable pageable);
    /** 会话内未读统计：单聊与群聊统一按「非本人发送」口径（群消息行 receiver_id=0，不能按 receiver 统计）。 */
    List<FriendChatMessage> findByConversationIdAndSenderIdNotAndReadStatus(Integer conversationId, Integer senderId, Integer readStatus);
    int countByConversationIdAndSenderIdNotAndReadStatus(Integer conversationId, Integer senderId, Integer readStatus);
    /** 会话内全部未读（含自己发给自己的系统私信）：整会话已读按「非本人发送或自发自收」过滤。 */
    List<FriendChatMessage> findByConversationIdAndReadStatus(Integer conversationId, Integer readStatus);
    /** 自发自收消息（系统私信/自助表情）的未读行：sender 与 receiver 同为本人。 */
    List<FriendChatMessage> findBySenderIdAndReceiverIdAndReadStatus(Integer senderId, Integer receiverId, Integer readStatus);
    List<FriendChatMessage> findByGroupIdOrderBySendTimeAsc(Integer groupId);
    /** 附件可读判定（群聊）：附件内容为消息行 content，任一群消息行引用即命中，归属再由 GroupService 校验。 */
    Optional<FriendChatMessage> findFirstByMessageContentAndMessageTypeAndGroupIdIsNotNull(String messageContent, Integer messageType);

    @org.springframework.data.jpa.repository.Query("select coalesce(max(m.serverSeq), 0) from FriendChatMessage m where m.conversationId = :conversationId")
    int maxServerSeq(@org.springframework.data.repository.query.Param("conversationId") Integer conversationId);

    /** 按关键词模糊搜索当前用户会话内的消息（引号内容已由服务层拼接通配符，这里只做 like 匹配）。 */
    @org.springframework.data.jpa.repository.Query("""
            select m from FriendChatMessage m
            where m.conversationId in :conversationIds
              and m.isRecall = false
              and m.messageContent like :keyword
            order by m.sendTime desc
            """)
    List<FriendChatMessage> searchInConversations(@org.springframework.data.repository.query.Param("conversationIds") java.util.Collection<Integer> conversationIds,
                                                  @org.springframework.data.repository.query.Param("keyword") String keyword,
                                                  Pageable pageable);

    /** 账号注销：删除该用户名下会话内的消息副本（不影响对方会话中的副本）。 */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from FriendChatMessage m where m.conversationId in :conversationIds")
    int deleteByConversationIds(@org.springframework.data.repository.query.Param("conversationIds") java.util.Collection<Integer> conversationIds);

    /**
     * 账号注销：把留在他人会话中的本人消息匿名化（保留会话完整性，不硬删）。
     * senderId 置 0 哨兵，正文替换为占位文本，同时清空引用快照、@列表与客户端幂等键。
     */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("update FriendChatMessage m set m.senderId = 0, "
            + "m.messageContent = :placeholder, m.quotePreview = null, m.mentionUserIds = null, m.clientMsgId = null "
            + "where m.senderId = :userId")
    int anonymizeBySenderId(@org.springframework.data.repository.query.Param("userId") Integer userId,
                            @org.springframework.data.repository.query.Param("placeholder") String placeholder);

    /** 群解散：删除该群全部消息。 */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from FriendChatMessage m where m.groupId = :groupId")
    int deleteByGroupId(@org.springframework.data.repository.query.Param("groupId") Integer groupId);

    /** 保留期清理：统计早于截止时间发送的消息数。 */
    long countBySendTimeBefore(java.time.LocalDateTime cutoff);

    /** 保留期清理：删除早于截止时间发送的消息（会话最近消息引用由会话仓储先行清理）。 */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from FriendChatMessage m where m.sendTime < :cutoff")
    int deleteBySendTimeBefore(@org.springframework.data.repository.query.Param("cutoff") java.time.LocalDateTime cutoff);
}
