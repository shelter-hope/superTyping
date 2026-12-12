package com.typinggame.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 绑定初始化结果：secret 仅返回一次，用于认证器 App 手动输入；
 * otpauthUri 为同一密钥的标准绑定链接，可复制或生成二维码。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MfaSetupDTO {
    private String secret;
    private String otpauthUri;
}
