package com.personalspace.llm.channel;

import java.util.List;
import java.util.Map;

/**
 * 创建/更新渠道的请求体；更新时 apiKey 省略或为空表示保留原 Key。
 */
public record ChannelInput(
        String providerCode,
        String name,
        String baseUrl,
        String apiKey,
        String defaultModel,
        List<String> models,
        Integer timeoutMs,
        Integer maxRetries,
        Boolean isDefault,
        Boolean enabled,
        Map<String, Object> extra) {
}
