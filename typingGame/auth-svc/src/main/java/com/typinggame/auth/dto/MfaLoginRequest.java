package com.typinggame.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 登录第二步：携带密码校验后签发的短期 challenge 令牌与验证码/恢复码。 */
@Data
public class MfaLoginRequest {

    @NotBlank(message = "登录凭证不能为空")
    private String mfaToken;

    @NotBlank(message = "验证码不能为空")
    @Size(max = 32, message = "验证码格式不正确")
    private String code;
}
