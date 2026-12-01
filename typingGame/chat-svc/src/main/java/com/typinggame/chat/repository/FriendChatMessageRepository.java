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
}
