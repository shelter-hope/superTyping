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

/** 用户自定义表情包：指向 chat_attachment（kind=8）的上传附件，按 sort_order 展示。 */
@Data
@Entity
@Table(name = "user_sticker")
public class UserSticker {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false)
    private Integer id;

    @Column(name = "user_id", nullable = false)
    private Integer userId;

    @Column(name = "attachment_id", nullable = false)
    private Integer attachmentId;

    @Column(name = "sort_order", nullable = false, columnDefinition = "INT DEFAULT 0")
    private Integer sortOrder = 0;

    @CreationTimestamp
    @Column(name = "create_time", insertable = true, updatable = false)
    private LocalDateTime createTime;
}
