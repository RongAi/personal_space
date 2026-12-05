package com.personalspace.common.web;

/**
 * 统一错误码。
 *
 * 语义约定（基线 §13.6 / 后端卷 §9.3）：
 *   - 跨租户访问、伪造租户头、租户上下文缺失/非法 一律归入 404 语义（TENANT_NOT_FOUND / TENANT_CONTEXT_INVALID），
 *     不暴露资源是否存在，防枚举；绝不可为跨租户请求返回 200 + 他租户数据。
 */
public enum ErrorCode {

    SUCCESS(0, "success"),

    PARAM_INVALID(40001, "参数无效"),

    UNAUTHORIZED(40101, "未认证或令牌无效"),
    TOKEN_REVOKED(40102, "令牌已吊销"),

    ACCESS_DENIED(40301, "无权访问"),

    // 跨租户 / 伪造租户头 / 上下文缺失 → 404，防枚举
    TENANT_NOT_FOUND(40401, "租户不存在或无权访问"),
    TENANT_CONTEXT_INVALID(40402, "租户上下文缺失或非法"),
    NOT_FOUND(40404, "资源不存在"),

    CONFLICT(40901, "资源冲突"),

    RATE_LIMITED(42901, "请求过于频繁"),

    INTERNAL_ERROR(50001, "服务器内部错误");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
