package com.personalspace.llm.channel;

import java.util.List;

/**
 * 渠道模型目录项。
 */
public record ChannelModel(
        long id,
        long channelId,
        String code,
        String label,
        List<String> capabilities,
        boolean enabled,
        boolean isDefault,
        int sortNo) {
}
