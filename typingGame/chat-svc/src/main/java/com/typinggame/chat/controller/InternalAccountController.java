package com.typinggame.chat.controller;

import com.typinggame.chat.service.application.AccountDataDeletionService;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内部账号清理接口：仅 auth-svc 注销编排调用，网关对 /internal/ 一律 404。
 * 幂等：重复调用不会产生额外副作用。
 */
@RestController
@RequestMapping("/api/v1/internal/accounts")
public class InternalAccountController {

    private final AccountDataDeletionService accountDataDeletionService;

    public InternalAccountController(AccountDataDeletionService accountDataDeletionService) {
        this.accountDataDeletionService = accountDataDeletionService;
    }

    /** 删除该用户聊天数据；消息在对方会话中匿名化而非硬删。 */
    @DeleteMapping("/{userId}")
    public ResponseEntity<ResultMessage<Boolean>> deleteAccountData(@PathVariable Integer userId) {
        return ResponseEntity.ok(ResultMessage.success(accountDataDeletionService.deleteUserData(userId)));
    }
}
