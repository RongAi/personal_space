package com.personalspace.llm.usage;

import java.time.LocalDateTime;

/**
 * 调用明细（不含提示词与响应原文）。
 */
public record RequestLogView(
        long id,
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
        LocalDateTime createdAt) {
}
