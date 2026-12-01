package com.typinggame.chat.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/** 群成员：群归属 + 角色（1群主/2成员）+ 群主禁言标记；群ID级联删除。 */
@Data
@Entity
@Table(name = "chat_group_member")
public class ChatGroupMember {
    public static final int ROLE_OWNER = 1;
    public static final int ROLE_MEMBER = 2;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Integer id;

    @Column(name = "group_id", nullable = false)
    private Integer groupId;

    @Column(name = "user_id", nullable = false)
    private Integer userId;

    @Column(name = "role", nullable = false)
    private Integer role = ROLE_MEMBER;

    @Column(name = "is_muted", nullable = false, columnDefinition = "TINYINT(1) DEFAULT 0")
    private Boolean isMuted = false;

    @CreationTimestamp
    @Column(name = "join_time", insertable = true, updatable = false)
    private LocalDateTime joinTime;
}
