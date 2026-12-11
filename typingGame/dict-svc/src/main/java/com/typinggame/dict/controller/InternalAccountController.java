package com.typinggame.dict.controller;

import com.typinggame.dict.service.AccountDataDeletionService;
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

    /** 删除该用户全部自定义词库与文件，幂等。 */
    @DeleteMapping("/{userId}")
    public ResponseEntity<ResultMessage<Boolean>> deleteAccountData(@PathVariable Integer userId) {
        return ResponseEntity.ok(ResultMessage.success(accountDataDeletionService.deleteUserData(userId)));
    }
}
