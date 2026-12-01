package com.typinggame.auth.service;

import com.typinggame.dto.auth.ChangePasswordDTO;
import com.typinggame.dto.auth.TokenResponseDTO;
import com.typinggame.dto.auth.UserRegisterDTO;

/**
 * 注册领域服务：跨服务建用户 + 本服务建凭证 + 失败补偿；以及凭证侧改密。
 */
public interface RegisterService {

    /**
     * 注册：user-svc 建用户主数据（含注册初始化）→ auth-svc 建凭证行 → 签发双 token。
     * 凭证写入失败时补偿删除用户主数据，避免残留半注册账号。
     */
    TokenResponseDTO register(UserRegisterDTO userRegisterDTO);

    /** 修改密码：校验旧密码与新密确认，仅更新本服务凭证表。 */
    boolean changePassword(Integer userId, ChangePasswordDTO changePasswordDTO);
}
