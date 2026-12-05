package com.personalspace.llm.channel;

import java.util.List;

/**
 * 运行时模型目录项：只暴露模型标识与能力，不暴露任何渠道凭证。
 */
public record ModelCatalogItem(
        long channelId,
        String channelName,
        String providerCode,
        String providerLabel,
        String model,
        String label,
        List<String> capabilities,
        boolean isDefault) {
}
