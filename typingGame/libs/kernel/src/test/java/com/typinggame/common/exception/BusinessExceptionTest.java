package com.typinggame.common.exception;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 业务异常契约：工厂方法必须映射到对应 HTTP 语义码，
 * 错误码枚举的 code 与默认文案是全局异常处理的唯一来源。
 */
class BusinessExceptionTest {

    @Test
    void factoriesMapToHttpSemanticCodes() {
        assertThat(BusinessException.badRequest("bad").getCode()).isEqualTo(400);
        assertThat(BusinessException.unauthorized("auth").getCode()).isEqualTo(401);
        assertThat(BusinessException.forbidden("denied").getCode()).isEqualTo(403);
        assertThat(BusinessException.notFound("missing").getCode()).isEqualTo(404);
        assertThat(BusinessException.internalError("boom").getCode()).isEqualTo(500);
    }

    @Test
    void constructorsKeepCustomCodeAndMessage() {
        BusinessException custom = new BusinessException(409, "conflict");
        assertThat(custom.getCode()).isEqualTo(409);
        assertThat(custom.getMessage()).isEqualTo("conflict");

        assertThat(new BusinessException("plain").getCode()).isEqualTo(400);
        assertThat(new BusinessException(ErrorCode.NOT_FOUND, "gone").getCode()).isEqualTo(404);
    }

    @Test
    void errorCodesExposeStableCodeAndDefaultMessage() {
        assertThat(ErrorCode.BAD_REQUEST.getCode()).isEqualTo(400);
        assertThat(ErrorCode.BAD_REQUEST.getDefaultMessage()).isEqualTo("参数错误");
        assertThat(ErrorCode.METHOD_NOT_ALLOWED.getCode()).isEqualTo(405);
        assertThat(ErrorCode.CONFLICT.getCode()).isEqualTo(409);
        assertThat(ErrorCode.INTERNAL_ERROR.getCode()).isEqualTo(500);
    }
}
