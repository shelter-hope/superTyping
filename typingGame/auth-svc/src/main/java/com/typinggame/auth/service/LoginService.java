package com.typinggame.auth.service;

import com.typinggame.auth.dto.MfaLoginRequest;
import com.typinggame.dto.auth.TokenResponseDTO;
import com.typinggame.dto.auth.UserLoginDTO;
import com.typinggame.dto.user.UserDTO;

/**
 * 登录领域服务：用户名密码校验与登录态资料查询。
 * 用户存在性查证依赖 user-svc（fail-closed），凭证比对基于本服务 auth_credential。
 */
public interface LoginService {

    /**
     * 用户名密码登录。
     * 账号已启用 MFA 时只返回 mfaRequired + 短期挑战令牌，不签发正式令牌；
     * 未启用时直接签发双 token 并更新双侧最近登录时间。
     */
    TokenResponseDTO login(UserLoginDTO userLoginDTO);

    /**
     * 登录第二步：校验 mfa_challenge 挑战令牌与 TOTP/恢复码，成功后签发正式双 token。
     * 失败按用户名计入登录失败次数，与密码错误共享同一锁定策略。
     */
    TokenResponseDTO completeMfaLogin(MfaLoginRequest request);

    /** 查询当前登录用户资料（转成 UserDTO，与 user-svc 旧 /me 响应一致）。 */
    UserDTO me(Integer userId);
}
