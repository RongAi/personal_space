package com.personalspace.llm.provider;

import java.util.List;

/**
 * 模型能力标记，前端按能力启用/禁用对应选项。
 */
public final class Capability {

    public static final String CHAT = "CHAT";
    public static final String STREAM = "STREAM";
    public static final String JSON_MODE = "JSON_MODE";
    public static final String TOOL_CALL = "TOOL_CALL";
    public static final String VISION = "VISION";
    public static final String EMBEDDING = "EMBEDDING";

    private Capability() {
    }

    public static List<String> chat() {
        return List.of(CHAT, STREAM);
    }

    public static List<String> chatJson() {
        return List.of(CHAT, STREAM, JSON_MODE);
    }

    public static List<String> chatJsonTool() {
        return List.of(CHAT, STREAM, JSON_MODE, TOOL_CALL);
    }
}
