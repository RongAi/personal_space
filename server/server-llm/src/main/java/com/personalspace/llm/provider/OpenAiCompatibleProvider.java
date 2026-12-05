package com.personalspace.llm.provider;

import java.net.URI;
import java.util.Locale;

/**
 * OpenAI 兼容协议的基础实现：{@code POST {baseUrl}/chat/completions}、{@code GET {baseUrl}/models}。
 */
public abstract class OpenAiCompatibleProvider implements LlmProvider {

    /**
     * 拼接 Base URL 与协议路径，自动处理结尾斜杠。
     */
    public static URI resolve(String baseUrl, String suffix) {
        String normalized = baseUrl == null ? "" : baseUrl.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (normalized.toLowerCase(Locale.ROOT).endsWith(suffix)) {
            return URI.create(normalized);
        }
        return URI.create(normalized + suffix);
    }
}
