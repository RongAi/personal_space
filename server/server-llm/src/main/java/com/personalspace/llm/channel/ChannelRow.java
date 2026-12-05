package com.personalspace.llm.channel;

import java.time.LocalDateTime;

/**
 * 渠道数据库行（含密文，仅在服务内部流转）。
 */
public record ChannelRow(
        long id,
        String channelUid,
        String providerCode,
        String name,
        String baseUrl,
        String apiKeyCipher,
        String apiKeyHint,
        String apiKeyFingerprint,
        LocalDateTime apiKeyUpdatedAt,
        String defaultModel,
        int timeoutMs,
        int maxRetries,
        boolean enabled,
        boolean isDefault,
        String extraJson,
        Boolean lastTestOk,
        Integer lastTestLatencyMs,
        LocalDateTime lastTestAt,
        long version,
        String createdBy,
        String updatedBy,
        LocalDateTime createdAt,
        LocalDateTime updatedAt) {
}
