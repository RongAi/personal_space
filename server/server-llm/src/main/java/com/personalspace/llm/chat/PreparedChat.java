package com.personalspace.llm.chat;

import com.personalspace.llm.channel.ChannelRow;
import com.personalspace.llm.provider.ProviderDescriptor;

/**
 * 已完成校验、渠道选择与密钥解密的对话上下文。
 *
 * <p>包含密钥明文与请求体，只在服务内部流转，禁止打印到日志。</p>
 */
public record PreparedChat(
        ChannelRow channel,
        ProviderDescriptor descriptor,
        String model,
        String requestBody,
        String apiKey,
        String promptDigest,
        Integer promptChars,
        String promptPreview) {
}
