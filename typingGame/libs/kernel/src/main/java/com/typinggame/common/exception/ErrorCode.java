package com.typinggame.common.exception;

/**
 * 统一错误码：code 与 HTTP 状态码一一对应，ResultMessage.code 必须取自本枚举。
 * 新增码值前先确认是否真的需要新的 HTTP 语义，避免业务层散落魔法数字。
 */
public enum ErrorCode {

    BAD_REQUEST(400, "参数错误"),
    UNAUTHORIZED(401, "未认证"),
    FORBIDDEN(403, "无权访问"),
    NOT_FOUND(404, "资源不存在"),
    METHOD_NOT_ALLOWED(405, "请求方法不支持"),
    CONFLICT(409, "业务冲突"),
    INTERNAL_ERROR(500, "服务器内部错误");

    private final int code;

    private final String defaultMessage;

    ErrorCode(int code, String defaultMessage) {
        this.code = code;
        this.defaultMessage = defaultMessage;
    }

    public int getCode() {
        return code;
    }

    public String getDefaultMessage() {
        return defaultMessage;
    }
}
