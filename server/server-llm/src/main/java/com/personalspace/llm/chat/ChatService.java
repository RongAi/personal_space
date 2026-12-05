package com.personalspace.llm.chat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.personalspace.llm.audit.Actor;
import com.personalspace.llm.channel.ChannelHeaders;
import com.personalspace.llm.channel.ChannelRow;
import com.personalspace.llm.channel.ChannelService;
import com.personalspace.llm.channel.ConnectivityService;
import com.personalspace.llm.config.LlmProperties;
import com.personalspace.llm.crypto.SecretCipher;
import com.personalspace.llm.error.ApiException;
import com.personalspace.llm.error.Codes;
import com.personalspace.llm.provider.LlmProvider;
import com.personalspace.llm.provider.LlmUsage;
import com.personalspace.llm.provider.ProviderDescriptor;
import com.personalspace.llm.provider.ProviderRegistry;
import com.personalspace.llm.usage.RequestLogEntry;
import com.personalspace.llm.usage.RequestLogRepository;
import jakarta.servlet.AsyncContext;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 对话编排：渠道选择、密钥解密、上游调用、重试、SSE 转发与调用日志。
 *
 * <p>默认不保存对话原文，只记录用量、状态、延迟与可选的提示词摘要。</p>
 */
@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    private final ChannelService channelService;
    private final ProviderRegistry registry;
    private final ConnectivityService connectivity;
    private final LlmProperties properties;
    private final ObjectMapper mapper;
    private final HttpClient client;
    private final RequestLogRepository requestLogs;
    private final ThreadPoolTaskExecutor streamExecutor;
    private final ScheduledExecutorService heartbeatScheduler;
    private final Map<String, Window> rateWindows = new ConcurrentHashMap<>();

    public ChatService(ChannelService channelService,
                       ProviderRegistry registry,
                       ConnectivityService connectivity,
                       LlmProperties properties,
                       ObjectMapper mapper,
                       HttpClient llmHttpClient,
                       RequestLogRepository requestLogs,
                       ThreadPoolTaskExecutor streamExecutor,
                       ScheduledExecutorService heartbeatScheduler) {
        this.channelService = channelService;
        this.registry = registry;
        this.connectivity = connectivity;
        this.properties = properties;
        this.mapper = mapper;
        this.client = llmHttpClient;
        this.requestLogs = requestLogs;
        this.streamExecutor = streamExecutor;
        this.heartbeatScheduler = heartbeatScheduler;
    }

    /**
     * 非流式对话：带指数退避重试，最终失败抛出已映射的 ApiException。
     */
    public Map<String, Object> complete(ChatRequest request, Actor actor, String requestId) {
        PreparedChat prepared = prepare(request, actor, false);
        ChannelRow channel = prepared.channel();
        ProviderDescriptor descriptor = prepared.descriptor();
        LlmProvider provider = registry.require(channel.providerCode());
        int attempts = Math.min(channel.maxRetries(), properties.getHttp().getMaxRetries()) + 1;

        for (int attempt = 1; attempt <= attempts; attempt++) {
            long start = System.nanoTime();
            Integer httpStatus = null;
            try {
                HttpRequest upstreamRequest = ChannelHeaders.builder(channel, prepared.apiKey(), mapper)
                        .uri(provider.chatUri(channel.baseUrl()))
                        .timeout(Duration.ofMillis(channel.timeoutMs()))
                        .POST(HttpRequest.BodyPublishers.ofString(prepared.requestBody()))
                        .build();
                HttpResponse<String> response = client.send(upstreamRequest, HttpResponse.BodyHandlers.ofString());
                httpStatus = response.statusCode();
                int latency = elapsedMs(start);
                if (success(httpStatus)) {
                    ParsedCompletion parsed = parseCompletion(response.body(), requestId, descriptor.code());
                    logCall(prepared, actor, requestId, false, "SUCCESS", httpStatus, null,
                            parsed.usage(), latency, attempt);
                    return parsed.body();
                }
                ApiException mapped = connectivity.mapStatus(httpStatus, ConnectivityService.retryAfter(response));
                if (connectivity.isRetryableStatus(httpStatus) && attempt < attempts) {
                    log.debug("上游可重试状态，准备重试 requestId={} status={} attempt={}", requestId, httpStatus, attempt);
                    backoff(attempt);
                    continue;
                }
                logCall(prepared, actor, requestId, false, "ERROR", httpStatus, mapped.code(),
                        LlmUsage.EMPTY, latency, attempt);
                throw mapped;
            } catch (IOException ex) {
                ApiException mapped = connectivity.mapIo(ex);
                if (attempt < attempts) {
                    log.debug("上游通信异常，准备重试 requestId={} attempt={}", requestId, attempt);
                    backoff(attempt);
                    continue;
                }
                logCall(prepared, actor, requestId, false, "ERROR", httpStatus, mapped.code(),
                        LlmUsage.EMPTY, elapsedMs(start), attempt);
                throw mapped;
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                logCall(prepared, actor, requestId, false, "ERROR", httpStatus, Codes.UPSTREAM_TIMEOUT,
                        LlmUsage.EMPTY, elapsedMs(start), attempt);
                throw new ApiException(HttpStatus.GATEWAY_TIMEOUT, Codes.UPSTREAM_TIMEOUT, "调用被中断");
            }
        }
        throw ApiException.internal(Codes.INTERNAL_ERROR, "对话调用未能完成");
    }

    /**
     * 校验 + 渠道/模型选择 + 密钥解密，准备流式或非流式请求。
     */
    public PreparedChat prepare(ChatRequest request, Actor actor, boolean stream) {
        validateRequest(request);
        checkRate(actor.subject());
        ChannelRow channel = channelService.resolveChannel(request.channelId());
        String model = channelService.resolveModel(channel, request.model());
        ProviderDescriptor descriptor = channelService.descriptorOf(channel);
        String apiKey = channelService.decryptKey(channel);
        String body = buildBody(request, model, stream);
        PromptMeta meta = promptMeta(request);
        return new PreparedChat(channel, descriptor, model, body, apiKey,
                meta.digest(), meta.chars(), meta.preview());
    }

    /**
     * 启动流式对话：创建 SSE 会话并提交到独立线程池。
     */
    public void runStream(PreparedChat prepared, Actor actor, String requestId, AsyncContext asyncContext) {
        StreamSession session;
        try {
            session = new StreamSession(asyncContext.getResponse().getOutputStream(), heartbeatScheduler);
        } catch (IOException ex) {
            safeComplete(asyncContext);
            return;
        }
        asyncContext.addListener(new AsyncListener() {
            @Override
            public void onComplete(AsyncEvent event) {
                session.close();
            }

            @Override
            public void onTimeout(AsyncEvent event) {
                session.markTimedOut();
                session.close();
                safeComplete(asyncContext);
            }

            @Override
            public void onError(AsyncEvent event) {
                session.close();
            }

            @Override
            public void onStartAsync(AsyncEvent event) {
                // 不支持异步重新开始
            }
        });
        try {
            streamExecutor.execute(() -> executeStream(prepared, actor, requestId, session, asyncContext));
        } catch (TaskRejectedException ex) {
            sendErrorSafe(session, Codes.RATE_LIMITED, "当前并发请求过多，请稍后重试", requestId);
            session.close();
            safeComplete(asyncContext);
        }
    }

    private void executeStream(PreparedChat prepared, Actor actor, String requestId,
                               StreamSession session, AsyncContext asyncContext) {
        long start = System.nanoTime();
        Integer httpStatus = null;
        String status = "SUCCESS";
        String errorCode = null;
        LlmUsage usage = LlmUsage.EMPTY;
        try {
            LlmProvider provider = registry.require(prepared.channel().providerCode());
            HttpRequest upstreamRequest = ChannelHeaders.builder(prepared.channel(), prepared.apiKey(), mapper)
                    .header("Accept", "text/event-stream")
                    .uri(provider.chatUri(prepared.channel().baseUrl()))
                    .timeout(Duration.ofMillis(properties.getHttp().getMaxTotalTimeoutMs()))
                    .POST(HttpRequest.BodyPublishers.ofString(prepared.requestBody()))
                    .build();
            HttpResponse<InputStream> response = client.send(upstreamRequest,
                    HttpResponse.BodyHandlers.ofInputStream());
            httpStatus = response.statusCode();
            if (!success(httpStatus)) {
                try (InputStream errorBody = response.body()) {
                    errorBody.readNBytes(1024);
                }
                throw connectivity.mapStatus(httpStatus, ConnectivityService.retryAfter(response));
            }
            InputStream upstream = response.body();
            session.attachUpstream(upstream);
            ScheduledFuture<?> firstTokenGuard = heartbeatScheduler.schedule(() -> {
                if (!session.isFirstTokenReceived() && !session.isClosed()) {
                    session.markTimedOut();
                }
            }, properties.getHttp().getFirstTokenTimeoutMs(), TimeUnit.MILLISECONDS);
            ScheduledFuture<?> totalGuard = heartbeatScheduler.schedule(() -> {
                if (!session.isClosed()) {
                    session.markTimedOut();
                }
            }, properties.getHttp().getMaxTotalTimeoutMs(), TimeUnit.MILLISECONDS);
            try {
                usage = readStream(upstream, session);
            } finally {
                firstTokenGuard.cancel(false);
                totalGuard.cancel(false);
            }
            if (!session.isClosed()) {
                if (usage.hasUsage()) {
                    session.sendData(usageJson(usage));
                }
                session.sendDone();
            }
        } catch (ApiException ex) {
            if (session.isClientAborted()) {
                status = "CLIENT_ABORTED";
            } else if (session.isTimedOut()) {
                status = "ERROR";
                errorCode = Codes.UPSTREAM_TIMEOUT;
                sendErrorSafe(session, Codes.UPSTREAM_TIMEOUT, "上游响应超时", requestId);
            } else {
                status = "ERROR";
                errorCode = ex.code();
                sendErrorSafe(session, ex.code(), ex.getMessage(), requestId);
            }
        } catch (IOException ex) {
            if (session.isClientAborted()) {
                status = "CLIENT_ABORTED";
            } else if (session.isTimedOut()) {
                status = "ERROR";
                errorCode = Codes.UPSTREAM_TIMEOUT;
                sendErrorSafe(session, Codes.UPSTREAM_TIMEOUT, "上游响应超时", requestId);
            } else {
                ApiException mapped = connectivity.mapIo(ex);
                status = "ERROR";
                errorCode = mapped.code();
                sendErrorSafe(session, mapped.code(), mapped.getMessage(), requestId);
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            status = "ERROR";
            errorCode = Codes.UPSTREAM_TIMEOUT;
            sendErrorSafe(session, Codes.UPSTREAM_TIMEOUT, "调用被中断", requestId);
        } catch (RuntimeException ex) {
            log.error("流式对话处理异常 requestId={}", requestId, ex);
            status = "ERROR";
            errorCode = Codes.INTERNAL_ERROR;
            sendErrorSafe(session, Codes.INTERNAL_ERROR, "服务器内部错误", requestId);
        } finally {
            session.close();
            logCall(prepared, actor, requestId, true, status, httpStatus, errorCode,
                    usage, elapsedMs(start), 1);
            safeComplete(asyncContext);
        }
    }

    private LlmUsage readStream(InputStream upstream, StreamSession session) throws IOException {
        LlmUsage usage = LlmUsage.EMPTY;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(upstream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (session.isClosed()) {
                    break;
                }
                if (line.isBlank() || line.startsWith(":")) {
                    continue;
                }
                if (!line.startsWith("data:")) {
                    continue;
                }
                String payload = line.substring(5).trim();
                if (payload.isEmpty()) {
                    continue;
                }
                if ("[DONE]".equals(payload)) {
                    break;
                }
                JsonNode node;
                try {
                    node = mapper.readTree(payload);
                } catch (JsonProcessingException ex) {
                    continue;
                }
                JsonNode usageNode = node.get("usage");
                if (usageNode != null && usageNode.isObject()) {
                    usage = LlmUsage.from(usageNode);
                }
                JsonNode choices = node.get("choices");
                if (choices != null && choices.isArray() && !choices.isEmpty()) {
                    JsonNode delta = choices.get(0).path("delta").path("content");
                    if (delta.isTextual() && !delta.asText().isEmpty()) {
                        session.markFirstToken();
                        Map<String, Object> data = new LinkedHashMap<>();
                        data.put("delta", delta.asText());
                        session.sendData(writeJson(data));
                    }
                }
            }
        }
        return usage;
    }

    private ParsedCompletion parseCompletion(String raw, String requestId, String providerCode) {
        JsonNode root;
        try {
            root = mapper.readTree(raw);
        } catch (JsonProcessingException ex) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, Codes.UPSTREAM_BAD_RESPONSE,
                    "上游返回内容不是合法 JSON");
        }
        if (root == null || !root.isObject()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, Codes.UPSTREAM_BAD_RESPONSE,
                    "上游返回内容不符合 OpenAI 兼容结构");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", textOrNull(root, "id"));
        body.put("object", root.path("object").asText("chat.completion"));
        JsonNode created = root.get("created");
        body.put("created", created != null && created.isNumber() ? created.asLong() : null);
        body.put("model", root.path("model").asText(providerCode));
        JsonNode choices = root.get("choices");
        body.put("choices", choices != null && choices.isArray()
                ? mapper.convertValue(choices, List.class) : List.of());
        JsonNode usageNode = root.get("usage");
        if (usageNode != null && usageNode.isObject()) {
            body.put("usage", mapper.convertValue(usageNode, Map.class));
        }
        body.put("requestId", requestId);
        return new ParsedCompletion(body, LlmUsage.from(usageNode));
    }

    private void validateRequest(ChatRequest request) {
        if (request == null) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "请求体不能为空");
        }
        List<ChatMessage> messages = request.messages();
        if (messages == null || messages.isEmpty()) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "messages 不能为空");
        }
        if (messages.size() > properties.getChat().getMaxMessages()) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST,
                    "messages 数量不能超过 " + properties.getChat().getMaxMessages());
        }
        long totalChars = 0;
        for (ChatMessage message : messages) {
            if (message == null || message.role() == null || message.content() == null) {
                throw ApiException.badRequest(Codes.INVALID_REQUEST, "messages 每项必须包含 role 与 content");
            }
            String role = message.role().trim();
            if (!role.equals("system") && !role.equals("user") && !role.equals("assistant")) {
                throw ApiException.badRequest(Codes.INVALID_REQUEST, "不支持的消息角色: " + role);
            }
            totalChars += message.content().length();
        }
        if (totalChars > properties.getChat().getMaxPromptChars()) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "提示词总长度超出限制");
        }
        if (request.temperature() != null && (request.temperature() < 0 || request.temperature() > 2)) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "temperature 必须在 0 到 2 之间");
        }
        if (request.maxTokens() != null && (request.maxTokens() < 1 || request.maxTokens() > 32768)) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "maxTokens 必须在 1 到 32768 之间");
        }
    }

    private String buildBody(ChatRequest request, String model, boolean stream) {
        ObjectNode body = mapper.createObjectNode();
        body.put("model", model);
        ArrayNode messages = body.putArray("messages");
        for (ChatMessage message : request.messages()) {
            ObjectNode node = messages.addObject();
            node.put("role", message.role().trim());
            node.put("content", message.content());
        }
        if (request.temperature() != null) {
            body.put("temperature", request.temperature());
        }
        if (request.maxTokens() != null) {
            body.put("max_tokens", request.maxTokens());
        }
        body.put("stream", stream);
        try {
            return mapper.writeValueAsString(body);
        } catch (JsonProcessingException ex) {
            throw ApiException.internal(Codes.INTERNAL_ERROR, "请求体序列化失败");
        }
    }

    private PromptMeta promptMeta(ChatRequest request) {
        if (!properties.getLog().isPromptSummary()) {
            return new PromptMeta(null, null, null);
        }
        StringBuilder joined = new StringBuilder();
        for (ChatMessage message : request.messages()) {
            joined.append(message.content()).append('\n');
        }
        String text = joined.toString();
        String digest = SecretCipher.fingerprint(text);
        String preview = text.length() <= 200 ? text : text.substring(0, 200);
        return new PromptMeta(digest, text.length(), preview);
    }

    private void checkRate(String subject) {
        long minute = System.currentTimeMillis() / 60000L;
        Window window = rateWindows.compute(subject,
                (key, current) -> current == null || current.minute != minute ? new Window(minute) : current);
        int count = window.count.incrementAndGet();
        if (count > properties.getChat().getRateLimitPerMinute()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, Codes.RATE_LIMITED, "调用过于频繁，请稍后重试");
        }
    }

    private void logCall(PreparedChat prepared, Actor actor, String requestId, boolean stream,
                         String status, Integer httpStatus, String errorCode, LlmUsage usage,
                         int latencyMs, int attempt) {
        try {
            requestLogs.insert(new RequestLogEntry(requestId, prepared.channel().id(),
                    actor.subject(), actor.username(), "chat", prepared.model(), stream, status,
                    httpStatus, errorCode, usage.promptTokens(), usage.completionTokens(),
                    usage.totalTokens(), latencyMs, attempt, actor.clientIp(),
                    prepared.promptDigest(), prepared.promptChars(), prepared.promptPreview()));
        } catch (Exception ex) {
            log.warn("调用日志写入失败 requestId={}", requestId, ex);
        }
    }

    private void sendErrorSafe(StreamSession session, String code, String message, String requestId) {
        if (session.isClosed()) {
            return;
        }
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("code", code);
            body.put("message", message);
            body.put("requestId", requestId);
            session.sendError(writeJson(body));
        } catch (IOException ignored) {
            // 客户端已断开，无需再写
        }
    }

    private String usageJson(LlmUsage usage) {
        Map<String, Object> counts = new LinkedHashMap<>();
        if (usage.promptTokens() != null) {
            counts.put("promptTokens", usage.promptTokens());
        }
        if (usage.completionTokens() != null) {
            counts.put("completionTokens", usage.completionTokens());
        }
        if (usage.totalTokens() != null) {
            counts.put("totalTokens", usage.totalTokens());
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("usage", counts);
        return writeJson(body);
    }

    private String writeJson(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }

    private void backoff(int attempt) {
        long delay = 300L * (1L << Math.min(attempt - 1, 4)) + ThreadLocalRandom.current().nextInt(100);
        try {
            Thread.sleep(delay);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static boolean success(int status) {
        return status >= 200 && status < 300;
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isTextual() ? value.asText() : null;
    }

    private static int elapsedMs(long startNanos) {
        return (int) Math.max(0, (System.nanoTime() - startNanos) / 1_000_000);
    }

    private static void safeComplete(AsyncContext asyncContext) {
        try {
            asyncContext.complete();
        } catch (IllegalStateException ignored) {
            // 已由容器完成
        }
    }

    private record PromptMeta(String digest, Integer chars, String preview) {
    }

    private record ParsedCompletion(Map<String, Object> body, LlmUsage usage) {
    }

    private static final class Window {
        private final long minute;
        private final AtomicInteger count = new AtomicInteger();

        private Window(long minute) {
            this.minute = minute;
        }
    }
}
