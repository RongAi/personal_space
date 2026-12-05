package com.personalspace.llm.usage;

/**
 * 调用日志写入模型（不含对话原文）。
 */
public record RequestLogEntry(
        String requestId,
        long channelId,
        String subject,
        String username,
        String endpoint,
        String model,
        boolean stream,
        String status,
        Integer httpStatus,
        String errorCode,
        Integer promptTokens,
        Integer completionTokens,
        Integer totalTokens,
        int latencyMs,
        int attempt,
        String clientIp,
        String promptDigest,
        Integer promptChars,
        String promptPreview) {
}
