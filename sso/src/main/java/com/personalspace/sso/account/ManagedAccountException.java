package com.personalspace.sso.account;

import org.springframework.http.HttpStatus;

/** 管理端账号操作的固定、可安全返回错误。 */
public class ManagedAccountException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ManagedAccountException(HttpStatus status, String code, String message) {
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

    public static ManagedAccountException badRequest(String message) {
        return new ManagedAccountException(HttpStatus.BAD_REQUEST, "INVALID_ACCOUNT_INPUT", message);
    }

    public static ManagedAccountException forbidden(String message) {
        return new ManagedAccountException(HttpStatus.FORBIDDEN, "FORBIDDEN", message);
    }

    public static ManagedAccountException notFound() {
        return new ManagedAccountException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "账号不存在");
    }

    public static ManagedAccountException conflict(String code, String message) {
        return new ManagedAccountException(HttpStatus.CONFLICT, code, message);
    }
}
