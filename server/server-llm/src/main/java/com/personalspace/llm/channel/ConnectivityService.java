package com.personalspace.llm.channel;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.personalspace.llm.error.ApiException;
import com.personalspace.llm.error.Codes;
import com.personalspace.llm.provider.LlmProvider;
import com.personalspace.llm.provider.ProviderRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import javax.net.ssl.SSLException;
import java.io.IOException;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 连通性测试与上游模型目录读取。
 *
 * <p>优先 {@code GET /models}；厂商不支持时退化为一次 {@code max_tokens=1} 的最小对话请求。</p>
 */
@Service
public class ConnectivityService {

    private final HttpClient client;
    private final ObjectMapper mapper;
    private final ProviderRegistry registry;

    public ConnectivityService(HttpClient llmHttpClient, ObjectMapper mapper, ProviderRegistry registry) {
        this.client = llmHttpClient;
        this.mapper = mapper;
        this.registry = registry;
    }

    public TestResult test(ChannelRow channel, String apiKey) {
        LlmProvider provider = registry.require(channel.providerCode());
        long start = System.nanoTime();
        HttpRequest request = ChannelHeaders.builder(channel, apiKey, mapper)
                .uri(provider.modelsUri(channel.baseUrl()))
                .timeout(Duration.ofMillis(channel.timeoutMs()))
                .GET()
                .build();
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            int latency = elapsed(start);
            int status = response.statusCode();
            if (success(status)) {
                return new TestResult(true, latency, status, "OK", "连接成功");
            }
            if (status == 400 || status == 404 || status == 405) {
                return testWithMinimalChat(channel, apiKey, provider, start);
            }
            ApiException mapped = mapStatus(status, null);
            return new TestResult(false, latency, status, mapped.code(), mapped.getMessage());
        } catch (HttpTimeoutException ex) {
            return new TestResult(false, elapsed(start), null, Codes.UPSTREAM_TIMEOUT, "上游响应超时");
        } catch (UnknownHostException | ConnectException ex) {
            return new TestResult(false, elapsed(start), null, Codes.UPSTREAM_UNREACHABLE, "无法连接上游服务");
        } catch (SSLException ex) {
            return new TestResult(false, elapsed(start), null, Codes.UPSTREAM_UNREACHABLE, "上游 TLS 握手失败");
        } catch (IOException ex) {
            return new TestResult(false, elapsed(start), null, Codes.UPSTREAM_BAD_RESPONSE, "上游通信异常");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new TestResult(false, elapsed(start), null, Codes.UPSTREAM_TIMEOUT, "测试被中断");
        }
    }

    /**
     * 读取上游模型目录；失败时抛出已映射的 ApiException，供管理端直接返回。
     */
    public List<String> fetchModels(ChannelRow channel, String apiKey) {
        LlmProvider provider = registry.require(channel.providerCode());
        HttpRequest request = ChannelHeaders.builder(channel, apiKey, mapper)
                .uri(provider.modelsUri(channel.baseUrl()))
                .timeout(Duration.ofMillis(channel.timeoutMs()))
                .GET()
                .build();
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (!success(response.statusCode())) {
                throw mapStatus(response.statusCode(), retryAfter(response));
            }
            JsonNode root = mapper.readTree(response.body());
            JsonNode data = root.path("data");
            if (!data.isArray()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, Codes.UPSTREAM_BAD_RESPONSE,
                        "上游模型列表格式不符合 OpenAI 规范");
            }
            LinkedHashSet<String> codes = new LinkedHashSet<>();
            for (JsonNode node : data) {
                String code = node.path("id").asText("").trim();
                if (!code.isEmpty()) {
                    codes.add(code);
                }
            }
            return new ArrayList<>(codes);
        } catch (IOException ex) {
            throw mapIo(ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, Codes.UPSTREAM_TIMEOUT, "读取模型列表被中断");
        }
    }

    public ApiException mapStatus(int status, Long retryAfterSeconds) {
        if (status == 401 || status == 403) {
            return new ApiException(HttpStatus.BAD_GATEWAY, Codes.UPSTREAM_AUTH_FAILED, "API Key 无效或已过期");
        }
        if (status == 429) {
            return new ApiException(HttpStatus.TOO_MANY_REQUESTS, Codes.UPSTREAM_RATE_LIMITED,
                    "上游限流，请稍后重试", retryAfterSeconds);
        }
        if (status >= 500) {
            return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, Codes.UPSTREAM_UNAVAILABLE,
                    "上游服务暂时不可用");
        }
        return new ApiException(HttpStatus.BAD_GATEWAY, Codes.UPSTREAM_BAD_RESPONSE, "上游返回异常响应");
    }

    public ApiException mapIo(IOException ex) {
        if (ex instanceof HttpTimeoutException) {
            return new ApiException(HttpStatus.GATEWAY_TIMEOUT, Codes.UPSTREAM_TIMEOUT, "上游响应超时");
        }
        if (ex instanceof UnknownHostException || ex instanceof ConnectException) {
            return new ApiException(HttpStatus.BAD_GATEWAY, Codes.UPSTREAM_UNREACHABLE, "无法连接上游服务");
        }
        if (ex instanceof SSLException) {
            return new ApiException(HttpStatus.BAD_GATEWAY, Codes.UPSTREAM_UNREACHABLE, "上游 TLS 握手失败");
        }
        return new ApiException(HttpStatus.BAD_GATEWAY, Codes.UPSTREAM_BAD_RESPONSE, "上游通信异常");
    }

    public boolean isRetryableStatus(int status) {
        return status == 429 || status >= 500;
    }

    private TestResult testWithMinimalChat(ChannelRow channel, String apiKey, LlmProvider provider, long start) {
        String model = channel.defaultModel();
        if (model == null || model.isBlank()) {
            return new TestResult(false, elapsed(start), null, Codes.UPSTREAM_BAD_RESPONSE,
                    "渠道未配置默认模型，无法执行最小对话测试");
        }
        ObjectNode body = mapper.createObjectNode();
        body.put("model", model);
        ArrayNode messages = body.putArray("messages");
        ObjectNode message = messages.addObject();
        message.put("role", "user");
        message.put("content", "ping");
        body.put("max_tokens", 1);
        body.put("stream", false);
        HttpRequest request;
        try {
            request = ChannelHeaders.builder(channel, apiKey, mapper)
                    .uri(provider.chatUri(channel.baseUrl()))
                    .timeout(Duration.ofMillis(channel.timeoutMs()))
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build();
        } catch (Exception ex) {
            return new TestResult(false, elapsed(start), null, Codes.INTERNAL_ERROR, "测试请求构造失败");
        }
        try {
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            int latency = elapsed(start);
            if (success(response.statusCode())) {
                return new TestResult(true, latency, response.statusCode(), "OK", "连接成功（最小对话）");
            }
            ApiException mapped = mapStatus(response.statusCode(), retryAfter(response));
            return new TestResult(false, latency, response.statusCode(), mapped.code(), mapped.getMessage());
        } catch (HttpTimeoutException ex) {
            return new TestResult(false, elapsed(start), null, Codes.UPSTREAM_TIMEOUT, "上游响应超时");
        } catch (IOException ex) {
            ApiException mapped = mapIo(ex);
            return new TestResult(false, elapsed(start), null, mapped.code(), mapped.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return new TestResult(false, elapsed(start), null, Codes.UPSTREAM_TIMEOUT, "测试被中断");
        }
    }

    public static Long retryAfter(HttpResponse<?> response) {
        return response.headers().firstValue("Retry-After").flatMap(value -> {
            try {
                return java.util.Optional.of(Long.parseLong(value.trim()));
            } catch (NumberFormatException ex) {
                return java.util.Optional.empty();
            }
        }).orElse(null);
    }

    private static boolean success(int status) {
        return status >= 200 && status < 300;
    }

    private static int elapsed(long startNanos) {
        return (int) Math.max(0, (System.nanoTime() - startNanos) / 1_000_000);
    }
}
