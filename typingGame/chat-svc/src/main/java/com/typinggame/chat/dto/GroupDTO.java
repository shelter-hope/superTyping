package com.typinggame.chat.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 群聊信息响应：群列表与群详情共用。 */
@Data
public class GroupDTO {
    private Integer id;
    private String name;
    private Integer ownerId;
    private String announcement;
    private Integer memberCount;
    private LocalDateTime createTime;
}
