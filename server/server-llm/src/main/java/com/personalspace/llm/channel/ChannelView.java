package com.personalspace.llm.channel;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 渠道脱敏视图：绝不包含密钥明文。
 */
public record ChannelView(
        long id,
        String providerCode,
        String providerLabel,
        String name,
        String baseUrl,
        String apiKeyMasked,
        LocalDateTime apiKeyUpdatedAt,
        String defaultModel,
        List<ModelView> models,
        int timeoutMs,
        int maxRetries,
        boolean enabled,
        boolean isDefault,
        long version,
        LastTest lastTest) {

    public record ModelView(String code, String label, List<String> capabilities, boolean enabled) {
    }

    public record LastTest(boolean ok, int latencyMs, LocalDateTime checkedAt) {
    }
}
