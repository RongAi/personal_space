package com.personalspace.sso.rbac;

import org.springframework.http.HttpStatus;

/** RBAC 内部管理接口的可预期错误；由 {@code InternalAdminRbacExceptionHandler} 转为标准错误体。 */
public class RbacException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public RbacException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public static RbacException badRequest(String code, String message) {
        return new RbacException(HttpStatus.BAD_REQUEST, code, message);
    }

    public static RbacException notFound(String message) {
        return new RbacException(HttpStatus.NOT_FOUND, "NOT_FOUND", message);
    }

    public static RbacException conflict(String code, String message) {
        return new RbacException(HttpStatus.CONFLICT, code, message);
    }

    public static RbacException invalidUri(String message) {
        return new RbacException(HttpStatus.BAD_REQUEST, "INVALID_REDIRECT_URI", message);
    }
}
