package com.typinggame.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 集群内建用户请求（调用方：auth-svc 注册流程）。
 * 只允许传展示字段，不携带密码——凭证归 auth-svc 独占，防止密码双写漂移。
 */
@Data
public class InternalUserCreateDTO {

    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 50, message = "用户名长度必须在3-50个字符之间")
    private String username;

    @NotBlank(message = "昵称不能为空")
    @Size(min = 1, max = 50, message = "昵称长度必须在1-50个字符之间")
    private String nickname;
}
