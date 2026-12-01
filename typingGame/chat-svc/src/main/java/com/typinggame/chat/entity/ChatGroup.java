package com.typinggame.chat.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

/** 群聊组：仅承载群名/群主/公告等群级属性；成员与权限在 ChatGroupMember。 */
@Data
@Entity
@Table(name = "chat_group")
public class ChatGroup {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Integer id;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Column(name = "owner_id", nullable = false)
    private Integer ownerId;

    @Column(name = "announcement", nullable = false, length = 500)
    private String announcement = "";

    @CreationTimestamp
    @Column(name = "create_time", insertable = true, updatable = false)
    private LocalDateTime createTime;

    @UpdateTimestamp
    @Column(name = "update_time", insertable = false, updatable = true)
    private LocalDateTime updateTime;
}
