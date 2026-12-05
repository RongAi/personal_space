package com.personalspace.llm.provider;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * 上游用量（token 计数）。
 */
public record LlmUsage(Integer promptTokens, Integer completionTokens, Integer totalTokens) {

    public static final LlmUsage EMPTY = new LlmUsage(null, null, null);

    public boolean hasUsage() {
        return promptTokens != null || completionTokens != null || totalTokens != null;
    }

    /**
     * 兼容 snake_case 与 camelCase 两种用量字段。
     */
    public static LlmUsage from(JsonNode usage) {
        if (usage == null || !usage.isObject()) {
            return EMPTY;
        }
        Integer prompt = intOrNull(usage, "prompt_tokens", "promptTokens");
        Integer completion = intOrNull(usage, "completion_tokens", "completionTokens");
        Integer total = intOrNull(usage, "total_tokens", "totalTokens");
        return new LlmUsage(prompt, completion, total);
    }

    private static Integer intOrNull(JsonNode node, String snake, String camel) {
        JsonNode value = node.has(snake) ? node.get(snake) : node.get(camel);
        if (value == null || value.isMissingNode() || value.isNull() || !value.canConvertToInt()) {
            return null;
        }
        return value.asInt();
    }
}
