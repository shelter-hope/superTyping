package com.typinggame.chat.dto;

import lombok.Data;

/**
 * 用户自定义表情包 DTO：attachmentId 指向 chat_attachment，
 * 前端经 /api/v1/messages/attachments/{attachmentId} 取图片。
 */
@Data
public class StickerDTO {
    private Integer id;
    private Integer attachmentId;
    private Integer sortOrder;
}
