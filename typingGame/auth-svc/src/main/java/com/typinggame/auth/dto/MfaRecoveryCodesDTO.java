package com.typinggame.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** 启用成功后的恢复码清单：只返回一次，服务端仅保存哈希。 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MfaRecoveryCodesDTO {
    private List<String> recoveryCodes;
}
