package com.typinggame.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 双因素认证状态：enabled 为当前绑定状态，required 表示角色策略要求启用，
 * recoveryCodesRemaining 为尚未使用的一次性恢复码数量。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MfaStatusDTO {
    private boolean enabled;
    private boolean required;
    private int recoveryCodesRemaining;
}
