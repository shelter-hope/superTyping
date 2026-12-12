package com.typinggame.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 绑定确认请求：仅接受认证器 App 当前 6 位验证码。 */
@Data
public class MfaCodeRequest {

    @NotBlank(message = "验证码不能为空")
    @Size(max = 16, message = "验证码格式不正确")
    private String code;
}
