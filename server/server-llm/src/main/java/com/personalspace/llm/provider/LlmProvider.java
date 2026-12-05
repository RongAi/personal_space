package com.personalspace.llm.provider;

import com.fasterxml.jackson.databind.JsonNode;

import java.net.URI;

/**
 * 大模型厂商 SPI。
 *
 * <p>绝大多数厂商兼容 OpenAI 协议，只需继承 {@link OpenAiCompatibleProvider} 并声明预设；
 * 协议不兼容的厂商实现本接口即可，无需改动 Controller、Service 与数据库。</p>
 */
public interface LlmProvider {

    ProviderDescriptor descriptor();

    default String code() {
        return descriptor().code();
    }

    default URI chatUri(String baseUrl) {
        return OpenAiCompatibleProvider.resolve(baseUrl, "/chat/completions");
    }

    default URI modelsUri(String baseUrl) {
        return OpenAiCompatibleProvider.resolve(baseUrl, "/models");
    }

    default LlmUsage parseUsage(JsonNode upstreamBody) {
        if (upstreamBody == null) {
            return LlmUsage.EMPTY;
        }
        return LlmUsage.from(upstreamBody.path("usage"));
    }
}
