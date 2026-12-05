package com.personalspace.llm.chat;

import com.personalspace.llm.audit.Actor;
import com.personalspace.llm.config.LlmProperties;
import com.personalspace.llm.web.RequestIdFilter;
import jakarta.servlet.AsyncContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

/**
 * 对话与流式对话。
 *
 * <p>{@code stream=false} 返回 OpenAI 兼容 JSON；{@code stream=true} 返回
 * {@code text/event-stream}，以 {@code data: [DONE]} 结束，异常使用 {@code event: error}。</p>
 */
@RestController
@RequestMapping("/api/llm")
public class ChatController {

    private final ChatService chatService;
    private final LlmProperties properties;

    public ChatController(ChatService chatService, LlmProperties properties) {
        this.chatService = chatService;
        this.properties = properties;
    }

    @PostMapping("/chat/completions")
    public Object completions(@AuthenticationPrincipal Jwt jwt,
                              @RequestBody ChatRequest request,
                              HttpServletRequest httpRequest,
                              HttpServletResponse response) throws IOException {
        String requestId = RequestIdFilter.current(httpRequest);
        if (requestId == null || requestId.isBlank()) {
            requestId = UUID.randomUUID().toString();
        }
        Actor actor = Actor.of(jwt, httpRequest);
        boolean stream = request != null && Boolean.TRUE.equals(request.stream());
        if (!stream) {
            return chatService.complete(request, actor, requestId);
        }
        PreparedChat prepared = chatService.prepare(request, actor, true);
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("text/event-stream");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-cache, no-transform");
        response.setHeader("Connection", "keep-alive");
        response.setHeader("X-Accel-Buffering", "no");
        response.flushBuffer();
        AsyncContext asyncContext = httpRequest.startAsync();
        asyncContext.setTimeout(properties.getHttp().getMaxTotalTimeoutMs() + 5000L);
        chatService.runStream(prepared, actor, requestId, asyncContext);
        return null;
    }
}
