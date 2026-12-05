package com.personalspace.llm.channel;

import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.http.HttpRequest;
import java.util.Map;

/**
 * 组装上游请求头：Bearer 鉴权 + 白名单 extra（headers / organization / apiVersion）。
 */
public final class ChannelHeaders {

    private ChannelHeaders() {
    }

    public static HttpRequest.Builder builder(ChannelRow channel, String apiKey, ObjectMapper mapper) {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json");
        Map<String, Object> extra = parseExtra(channel.extraJson(), mapper);
        Object headers = extra.get("headers");
        if (headers instanceof Map<?, ?> map) {
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String name = String.valueOf(entry.getKey());
                if (name.equalsIgnoreCase("Authorization") || name.equalsIgnoreCase("Host")
                        || name.equalsIgnoreCase("Content-Length")) {
                    continue;
                }
                builder.header(name, String.valueOf(entry.getValue()));
            }
        }
        Object organization = extra.get("organization");
        if (organization instanceof String value && !value.isBlank()) {
            builder.header("OpenAI-Organization", value);
        }
        Object apiVersion = extra.get("apiVersion");
        if (apiVersion instanceof String value && !value.isBlank()) {
            builder.header("api-version", value);
        }
        return builder;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parseExtra(String json, ObjectMapper mapper) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            return mapper.readValue(json, Map.class);
        } catch (Exception ex) {
            return Map.of();
        }
    }
}
