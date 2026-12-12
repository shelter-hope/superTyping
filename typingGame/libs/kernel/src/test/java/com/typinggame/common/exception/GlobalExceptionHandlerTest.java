package com.typinggame.common.exception;

import com.typinggame.vo.ResultMessage;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 全局异常映射契约：业务码与 HTTP 状态一一对应，校验类异常返回字段级明细，
 * 未知异常统一 500 且不向客户端泄露内部信息。
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void businessExceptionKeepsItsHttpStatusAndMessage() {
        ResponseEntity<ResultMessage<Object>> response =
                handler.handleBusinessException(new BusinessException(ErrorCode.NOT_FOUND, "记录不存在"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getCode()).isEqualTo(404);
        assertThat(response.getBody().getMsg()).isEqualTo("记录不存在");
    }

    @Test
    void illegalArgumentAndStateMapTo400And409() {
        ResponseEntity<ResultMessage<Object>> badRequest = handler.handleIllegalArgumentException(
                new IllegalArgumentException("bad input"));
        assertThat(badRequest.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(badRequest.getBody().getCode()).isEqualTo(400);
        assertThat(badRequest.getBody().getMsg()).isEqualTo("bad input");

        ResponseEntity<ResultMessage<Object>> conflict = handler.handleIllegalStateException(
                new IllegalStateException("conflict"));
        assertThat(conflict.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(conflict.getBody().getCode()).isEqualTo(409);
    }

    @Test
    void accessDeniedUsesDefaultForbiddenMessage() {
        ResponseEntity<ResultMessage<Object>> response =
                handler.handleAccessDeniedException(new AccessDeniedException("denied"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(response.getBody().getCode()).isEqualTo(403);
        assertThat(response.getBody().getMsg()).isEqualTo(ErrorCode.FORBIDDEN.getDefaultMessage());
    }

    @Test
    void beanValidationErrorsAreReturnedPerField() {
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "request");
        binding.addError(new FieldError("request", "username", "不能为空"));
        binding.addError(new FieldError("request", "password", "长度不足"));
        MethodArgumentNotValidException exception =
                new MethodArgumentNotValidException(null, binding);

        ResponseEntity<ResultMessage<Map<String, String>>> response =
                handler.handleValidationException(exception);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getMsg()).isEqualTo("参数校验失败");
        assertThat(response.getBody().getData()).containsEntry("username", "不能为空")
                .containsEntry("password", "长度不足");
    }

    @Test
    @SuppressWarnings("unchecked")
    void constraintViolationsAreReturnedPerProperty() {
        ConstraintViolation<Object> violation = mock(ConstraintViolation.class);
        Path path = mock(Path.class);
        when(path.toString()).thenReturn("pageSize");
        when(violation.getPropertyPath()).thenReturn(path);
        when(violation.getMessage()).thenReturn("必须在 1 到 200 之间");

        ResponseEntity<ResultMessage<Object>> response = handler.handleConstraintViolationException(
                new ConstraintViolationException(Set.of(violation)));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().getData())
                .isEqualTo(Map.of("pageSize", "必须在 1 到 200 之间"));
    }

    @Test
    void missingAndMismatchedParametersProduceActionableMessages() {
        ResponseEntity<ResultMessage<Object>> missing = handler.handleMissingServletRequestParameterException(
                new MissingServletRequestParameterException("page", "int"));
        assertThat(missing.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(missing.getBody().getMsg()).isEqualTo("缺少必要参数: page");

        ResponseEntity<ResultMessage<Object>> mismatch = handler.handleMethodArgumentTypeMismatchException(
                new MethodArgumentTypeMismatchException("abc", Integer.class, "page", null, null));
        assertThat(mismatch.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(mismatch.getBody().getMsg()).isEqualTo("参数类型错误: page");
    }

    @Test
    void methodNotSupportedListsAllowedMethods() {
        ResponseEntity<ResultMessage<Object>> response = handler.handleHttpRequestMethodNotSupportedException(
                new HttpRequestMethodNotSupportedException("PATCH", java.util.List.of("GET", "POST")));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(response.getBody().getCode()).isEqualTo(405);
        assertThat(response.getBody().getMsg()).contains("GET")
                .contains("POST");
    }

    @Test
    void methodNotSupportedWithoutSupportedMethodsStillResponds() {
        ResponseEntity<ResultMessage<Object>> response = handler.handleHttpRequestMethodNotSupportedException(
                new HttpRequestMethodNotSupportedException("PATCH"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
        assertThat(response.getBody().getMsg()).isEqualTo("请求方法不支持，可用方法: ");
    }

    @Test
    void uploadTooLargeAndUnknownException() {
        ResponseEntity<ResultMessage<Object>> upload = handler.handleMaxUploadSizeExceededException(
                new MaxUploadSizeExceededException(1024));
        assertThat(upload.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(upload.getBody().getMsg()).isEqualTo("上传文件大小超过限制");

        ResponseEntity<ResultMessage<Object>> unknown = handler.handleGenericException(
                new RuntimeException("sensitive detail"));
        assertThat(unknown.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(unknown.getBody().getCode()).isEqualTo(500);
        assertThat(unknown.getBody().getMsg()).isEqualTo(ErrorCode.INTERNAL_ERROR.getDefaultMessage())
                .doesNotContain("sensitive detail");
    }

}
