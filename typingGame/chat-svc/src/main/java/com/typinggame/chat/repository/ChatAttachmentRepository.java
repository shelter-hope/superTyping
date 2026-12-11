package com.typinggame.chat.repository;

import com.typinggame.chat.entity.ChatAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ChatAttachmentRepository extends JpaRepository<ChatAttachment, Integer> {

    /** 账号注销：找出待删除的附件元数据，用于同步清理磁盘文件。 */
    java.util.List<ChatAttachment> findByOwnerId(Integer ownerId);

    /** 账号注销：删除该用户全部附件元数据。 */
    void deleteByOwnerId(Integer ownerId);

    /** 保留期清理：找出早于截止时间的附件，用于同步删除磁盘文件。 */
    java.util.List<ChatAttachment> findByCreateTimeBefore(java.time.LocalDateTime cutoff);

    /** 保留期清理：删除早于截止时间的附件元数据。 */
    @org.springframework.data.jpa.repository.Modifying
    @org.springframework.data.jpa.repository.Query("delete from ChatAttachment a where a.createTime < :cutoff")
    int deleteByCreateTimeBefore(@org.springframework.data.repository.query.Param("cutoff") java.time.LocalDateTime cutoff);
}
