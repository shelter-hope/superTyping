package com.typinggame.admin.controller;

import com.typinggame.admin.service.AccountDataDeletionService;
import com.typinggame.vo.ResultMessage;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 内部账号清理接口：仅 auth-svc 注销编排调用，网关对 /internal/ 一律 404。 */
@RestController
@RequestMapping("/api/v1/internal/accounts")
public class InternalAccountController {

    private final AccountDataDeletionService accountDataDeletionService;

    public InternalAccountController(AccountDataDeletionService accountDataDeletionService) {
        this.accountDataDeletionService = accountDataDeletionService;
    }

    /** 匿名化该用户的后台操作日志（审计记录保留，操作人置空）。 */
    @DeleteMapping("/{userId}")
    public ResponseEntity<ResultMessage<Boolean>> deleteAccountData(@PathVariable Integer userId) {
        return ResponseEntity.ok(ResultMessage.success(accountDataDeletionService.deleteUserData(userId)));
    }
}
