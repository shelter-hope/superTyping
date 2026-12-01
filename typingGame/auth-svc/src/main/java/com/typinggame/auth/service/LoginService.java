package com.typinggame.auth.service;

import com.typinggame.dto.auth.TokenResponseDTO;
import com.typinggame.dto.auth.UserLoginDTO;
import com.typinggame.dto.user.UserDTO;

/**
 * 登录领域服务：用户名密码校验与登录态资料查询。
 * 用户存在性查证依赖 user-svc（fail-closed），凭证比对基于本服务 auth_credential。
 */
public interface LoginService {

    /** 用户名密码登录；成功签发双 token 并更新双侧最近登录时间。 */
    TokenResponseDTO login(UserLoginDTO userLoginDTO);

    /** 查询当前登录用户资料（转成 UserDTO，与 user-svc 旧 /me 响应一致）。 */
    UserDTO me(Integer userId);
}
