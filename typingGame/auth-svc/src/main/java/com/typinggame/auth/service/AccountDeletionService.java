package com.typinggame.auth.service;

import com.typinggame.dto.auth.DeleteAccountDTO;

/**
 * 账号注销编排：重验身份 → 跨服务清理数据 → 删除本服务凭证并让全部令牌失效。
 * 数据清理未全部成功时不删除凭证，保留账号供用户重试。
 */
public interface AccountDeletionService {

    /** 注销当前登录用户；userId 必须取自认证上下文。 */
    void deleteAccount(Integer userId, DeleteAccountDTO deleteAccountDTO);
}
