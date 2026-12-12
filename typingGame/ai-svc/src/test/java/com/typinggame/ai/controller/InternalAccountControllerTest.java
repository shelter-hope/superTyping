package com.typinggame.ai.controller;

import com.typinggame.ai.service.AccountDataDeletionService;
import com.typinggame.vo.ResultMessage;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 内部账号清理接口：注销编排依赖其幂等删除结果，返回体必须稳定为 success 包装。
 */
class InternalAccountControllerTest {

    private final AccountDataDeletionService deletionService = mock(AccountDataDeletionService.class);
    private final InternalAccountController controller = new InternalAccountController(deletionService);

    @Test
    void deleteAccountDataReturnsDeletionResult() {
        when(deletionService.deleteUserData(7)).thenReturn(true);

        ResponseEntity<ResultMessage<Boolean>> response = controller.deleteAccountData(7);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(200, response.getBody().getCode());
        assertTrue(response.getBody().getData());
        verify(deletionService).deleteUserData(7);
    }
}
