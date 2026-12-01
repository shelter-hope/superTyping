package com.typinggame.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/** 建群请求：群名必填，初始成员可空。 */
@Data
public class CreateGroupRequest {
    @NotBlank(message = "群名称不能为空")
    @Size(max = 50, message = "群名称不能超过50字")
    private String name;

    /** 初始成员用户ID（不含创建者本人，创建者自动入群）。 */
    private List<Integer> memberIds;
}
