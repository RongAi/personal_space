package com.personalspace.llm.chat;

import java.util.List;

/**
 * 对话请求体（OpenAI 兼容子集）。
 */
public record ChatRequest(
        Long channelId,
        String model,
        List<ChatMessage> messages,
        Double temperature,
        Integer maxTokens,
        Boolean stream) {
}
