package com.typinggame.chat.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/** 邀请入群请求。 */
@Data
public class InviteGroupRequest {
    @NotEmpty(message = "请选择邀请成员")
    private List<Integer> memberIds;
}
