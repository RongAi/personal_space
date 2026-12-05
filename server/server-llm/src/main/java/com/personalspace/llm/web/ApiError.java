package com.personalspace.llm.web;

/**
 * 统一错误响应体：{ code, message, requestId }。
 */
public record ApiError(String code, String message, String requestId) {
}
