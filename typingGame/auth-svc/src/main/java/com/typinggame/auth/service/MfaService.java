package com.typinggame.auth.service;

import com.typinggame.auth.dto.MfaRecoveryCodesDTO;
import com.typinggame.auth.dto.MfaSetupDTO;
import com.typinggame.auth.dto.MfaStatusDTO;
import com.typinggame.auth.entity.AuthCredential;

/**
 * 双因素认证领域服务：绑定、启用、停用与登录校验。
 * 密钥只以密文落库，恢复码只存 BCrypt 哈希；审计事件在事务提交后上报 admin-svc。
 */
public interface MfaService {

    /** 当前账号 MFA 状态；角色策略要求启用但未绑定时 required=true。 */
    MfaStatusDTO status(Integer userId);

    /** 生成新的 TOTP 密钥并暂存（未启用），返回一次性的密钥与绑定链接。 */
    MfaSetupDTO beginSetup(Integer userId);

    /** 校验 6 位验证码后启用 MFA，返回一次性恢复码；成功后旧恢复码全部失效。 */
    MfaRecoveryCodesDTO enable(Integer userId, String code);

    /** 密码 + 验证码/恢复码双重确认后停用；被策略强制的角色不允许停用。 */
    void disable(Integer userId, String password, String code);

    /**
     * 登录第二步校验：6 位 TOTP（拒绝同一时间步重放）或一次性恢复码（用后即删）。
     * 返回 false 由调用方统一计失败次数与文案，避免泄露具体失败原因。
     */
    boolean verifyForLogin(AuthCredential credential, String code);
}
