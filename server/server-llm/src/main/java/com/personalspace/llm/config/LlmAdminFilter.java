package com.personalspace.llm.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.llm.directory.DirectoryService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 管理员授权过滤器：管理端始终校验；当 {@code llm.chat.access=admin} 时，
 * 对话与模型目录同样要求管理员身份。
 */
public class LlmAdminFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(LlmAdminFilter.class);

    private final DirectoryService directory;
    private final ObjectMapper mapper;
    private final boolean restrictChatToAdmin;

    public LlmAdminFilter(DirectoryService directory, ObjectMapper mapper, LlmProperties properties) {
        this.directory = directory;
        this.mapper = mapper;
        this.restrictChatToAdmin = "admin".equalsIgnoreCase(properties.getChat().getAccess());
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (path.equals("/api/llm/admin") || path.startsWith("/api/llm/admin/")) {
            return false;
        }
        if (!restrictChatToAdmin) {
            return true;
        }
        return !(path.equals("/api/llm/models") || path.equals("/api/llm/chat") || path.startsWith("/api/llm/chat/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            filterChain.doFilter(request, response);
            return;
        }
        if (!(authentication.getPrincipal() instanceof Jwt jwt)
                || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            write(response, HttpServletResponse.SC_FORBIDDEN, "FORBIDDEN", "需要有效管理员成员身份");
            return;
        }
        boolean admin;
        try {
            admin = directory.isAdmin(jwt.getSubject());
        } catch (RuntimeException ex) {
            log.error("管理员成员身份查询失败", ex);
            write(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "INTERNAL_ERROR", "服务器内部错误");
            return;
        }
        if (!admin) {
            write(response, HttpServletResponse.SC_FORBIDDEN, "FORBIDDEN", "需要管理员权限");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private void write(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message);
        mapper.writeValue(response.getWriter(), body);
    }
}
