package com.personalspace.llm.error;

/**
 * 大模型模块统一错误码（与设计文档 §7.1 一致）。
 */
public final class Codes {

    public static final String INVALID_REQUEST = "LLM_INVALID_REQUEST";
    public static final String MODEL_NOT_ALLOWED = "LLM_MODEL_NOT_ALLOWED";
    public static final String CHANNEL_NOT_FOUND = "LLM_CHANNEL_NOT_FOUND";
    public static final String CHANNEL_DISABLED = "LLM_CHANNEL_DISABLED";
    public static final String CHANNEL_NAME_DUPLICATED = "LLM_CHANNEL_NAME_DUPLICATED";
    public static final String NO_AVAILABLE_CHANNEL = "LLM_NO_AVAILABLE_CHANNEL";
    public static final String RATE_LIMITED = "LLM_RATE_LIMITED";
    public static final String UPSTREAM_RATE_LIMITED = "LLM_UPSTREAM_RATE_LIMITED";
    public static final String UPSTREAM_AUTH_FAILED = "LLM_UPSTREAM_AUTH_FAILED";
    public static final String UPSTREAM_UNREACHABLE = "LLM_UPSTREAM_UNREACHABLE";
    public static final String UPSTREAM_BAD_RESPONSE = "LLM_UPSTREAM_BAD_RESPONSE";
    public static final String UPSTREAM_UNAVAILABLE = "LLM_UPSTREAM_UNAVAILABLE";
    public static final String UPSTREAM_TIMEOUT = "LLM_UPSTREAM_TIMEOUT";
    public static final String KEY_DECRYPT_FAILED = "LLM_KEY_DECRYPT_FAILED";
    public static final String INTERNAL_ERROR = "LLM_INTERNAL_ERROR";

    private Codes() {
    }
}
