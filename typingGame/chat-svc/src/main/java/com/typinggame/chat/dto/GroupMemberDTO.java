package com.typinggame.chat.dto;

import lombok.Data;

import java.time.LocalDateTime;

/** 群成员响应：昵称/头像经 user-svc 批量资料接口补齐。 */
@Data
public class GroupMemberDTO {
    private Integer userId;
    private String nickname;
    private String username;
    private String avatar;
    private Integer role;    // 1-群主 2-成员
    private Boolean muted;   // 是否被群主禁言
    private LocalDateTime joinTime;
}
