package com.typinggame.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** 停用双因素认证：密码 + 当前验证码（或一次性恢复码）双重确认。 */
@Data
public class MfaDisableRequest {

    @NotBlank(message = "密码不能为空")
    private String password;

    @NotBlank(message = "验证码不能为空")
    @Size(max = 32, message = "验证码格式不正确")
    private String code;
}
