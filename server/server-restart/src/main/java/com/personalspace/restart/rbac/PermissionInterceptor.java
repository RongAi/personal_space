package com.personalspace.restart.rbac;

import com.personalspace.restart.error.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 端点级权限拦截器。
 *
 * <p>{@code restart.rbac.enforce=false} 时为影子模式：只计算并记录缺失权限，不阻断请求，
 * 用于上线前比对。开启后不满足 {@link RequirePermission} 返回 403 PERMISSION_DENIED。</p>
 */
@Component
public class PermissionInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(PermissionInterceptor.class);

    private final PermissionResolver resolver;
    private final boolean enforce;

    public PermissionInterceptor(PermissionResolver resolver,
                                 @Value("${restart.rbac.enforce:false}") boolean enforce) {
        this.resolver = resolver;
        this.enforce = enforce;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (!(handler instanceof HandlerMethod method)) {
            return true;
        }
        RequirePermission annotation = method.getMethodAnnotation(RequirePermission.class);
        if (annotation == null) {
            annotation = method.getBeanType().getAnnotation(RequirePermission.class);
        }
        if (annotation == null) {
            return true;
        }

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof Jwt jwt)) {
            throw ApiException.unauthorized("需要有效 JWT");
        }
        String subject = jwt.getSubject();
        PermissionResolver.PermissionSnapshot snapshot = resolver.resolve(subject);

        List<String> required = List.of(annotation.value());
        boolean allowed = annotation.mode() == RequirePermission.Mode.ALL
                ? required.stream().allMatch(p -> PermissionResolver.has(snapshot, p))
                : required.stream().anyMatch(p -> PermissionResolver.has(snapshot, p));

        if (allowed) {
            return true;
        }

        List<String> missing = new ArrayList<>(required);
        if (!enforce) {
            log.warn("RBAC 影子模式：subject={} path={} 缺少权限 {}，当前角色={}",
                    subject, request.getRequestURI(), missing, snapshot.roles());
            return true;
        }
        throw new ApiException(HttpStatus.FORBIDDEN, "PERMISSION_DENIED",
                "缺少访问权限：" + String.join(",", missing),
                Map.of("requiredPermission", missing.get(0), "missingPermissions", missing));
    }
}
