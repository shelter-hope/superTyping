package com.typinggame.dto.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 注销账号请求：必须同时提供当前密码与用户名确认口令。
 * 双重校验用于防止令牌泄漏后被直接注销，确认文本由服务端与当前用户名比对。
 */
@Data
public class DeleteAccountDTO {

    @NotBlank(message = "密码不能为空")
    private String password;

    @NotBlank(message = "请输入用户名以确认注销")
    @Size(max = 50, message = "确认文本过长")
    private String confirmText;
}
