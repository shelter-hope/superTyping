package com.typinggame.game.controller;

import com.typinggame.game.service.AccountDataDeletionService;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内部账号清理接口：仅 auth-svc 注销编排调用，网关对 /internal/ 一律 404，不对外暴露。
 * 幂等：用户不存在或已清理时同样返回成功，便于编排方安全重试。
 */
@RestController
@RequestMapping("/api/v1/internal/accounts")
public class InternalAccountController {

    private final AccountDataDeletionService accountDataDeletionService;

    public InternalAccountController(AccountDataDeletionService accountDataDeletionService) {
        this.accountDataDeletionService = accountDataDeletionService;
    }

    /** 删除指定用户在 game-core 的全部数据；userId 由编排方从登录态解析后传入。 */
    @DeleteMapping("/{userId}")
    public ResponseEntity<ResultMessage<Boolean>> deleteAccountData(@PathVariable Integer userId) {
        boolean handled = accountDataDeletionService.deleteUserData(userId);
        return ResponseEntity.ok(ResultMessage.success(handled));
    }
}
