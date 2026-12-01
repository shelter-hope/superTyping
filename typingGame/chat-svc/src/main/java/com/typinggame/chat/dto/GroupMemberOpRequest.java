package com.typinggame.chat.dto;

import lombok.Data;

/** 群主禁言操作请求；目标成员由路径变量携带，body 仅表禁言开关。 */
@Data
public class GroupMemberOpRequest {

    /** true-禁言 false-解除禁言。 */
    private Boolean muted;
}
