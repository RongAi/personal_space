package com.personalspace.restart.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.restart.directory.DirectoryService;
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
import java.util.Map;

public class AdminAuthorizationFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AdminAuthorizationFilter.class);
    private static final String ADMIN_PATH = "/api/restart/admin";

    private final DirectoryService directory;
    private final ObjectMapper mapper;
    private final boolean rbacEnforce;

    public AdminAuthorizationFilter(DirectoryService directory, ObjectMapper mapper) {
        this(directory, mapper, false);
    }

    public AdminAuthorizationFilter(DirectoryService directory, ObjectMapper mapper, boolean rbacEnforce) {
        this.directory = directory;
        this.mapper = mapper;
        this.rbacEnforce = rbacEnforce;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return !path.equals(ADMIN_PATH) && !path.startsWith(ADMIN_PATH + "/");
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
        boolean allowed;
        try {
            // 强制模式下只要求“有效活跃成员”，细粒度权限由 PermissionInterceptor 裁决；
            // 关闭时回到旧行为（必须是 tenant_admin），作为回滚开关。
            allowed = rbacEnforce
                    ? directory.findActiveMember(jwt.getSubject()).isPresent()
                    : directory.isAdmin(jwt.getSubject());
        } catch (RuntimeException ex) {
            log.error("管理员成员身份查询失败", ex);
            write(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "INTERNAL_ERROR", "服务器内部错误");
            return;
        }
        if (!allowed) {
            write(response, HttpServletResponse.SC_FORBIDDEN, "ADMIN_REQUIRED",
                    rbacEnforce ? "需要有效成员身份" : "需要管理员权限");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private void write(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        mapper.writeValue(response.getWriter(), Map.of("code", code, "message", message));
    }
}
