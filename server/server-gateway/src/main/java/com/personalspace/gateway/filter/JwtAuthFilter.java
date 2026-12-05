package com.personalspace.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * JWT 鉴权占位过滤器（骨架阶段：先放行并打日志）。
 *
 * <p>TODO 实现点（见后端卷 §9 / §6.5 / 架构卷 §4.7）：
 * <ol>
 *   <li>本地 JWKS 验签（NimbusJwtDecoder + JWKS 缓存）；遇未知 kid 触发强制刷新，刷新失败沿用缓存并告警；验签失败 → 401。</li>
 *   <li>消费 jti 黑名单：取 token.jti → Redis EXISTS → 命中 → 401 AUTH_TOKEN_REVOKED；每次请求实时查，不做本地正缓存。</li>
 *   <li>tid 透传与三重一致性：从验签后的 JWT 取 tid（唯一租户凭据），与 URL 路径 tid / 资源 owner tid 校验；
 *       缺 tid / 非法 / 不一致 → fail-closed 返回 404，绝不放行。</li>
 *   <li>客户端自定义 X-Tenant-Id 头仅作展示层提示，不得参与 TenantContext 构造；伪造记 L2 告警 + 指标。</li>
 * </ol>
 * 当前实现：仅从 Authorization 解析 JWT payload 提取 tid 并透传到下游头，不验签、不阻断。
 */
@Component
public class JwtAuthFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(JwtAuthFilter.class);
    private static final int ORDER = -50;
    private static final Pattern TID_PATTERN = Pattern.compile("\"tid\"\\s*:\\s*\"([^\"]*)\"");
    public static final String TENANT_HEADER = "X-Tenant-Id";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest.Builder requestBuilder = exchange.getRequest().mutate();

        String auth = exchange.getRequest().getHeaders().getFirst("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            String token = auth.substring(7).trim();
            String tid = extractTidClaim(token);
            if (tid != null && !tid.isBlank()) {
                // 透传 tid 到下游，仅作展示/一致性校验参考；server-core 的 TenantContext 只信任验签 JWT 的 tid claim。
                requestBuilder.header(TENANT_HEADER, tid);
            }
        }

        log.debug("JwtAuthFilter 占位放行，path={}", exchange.getRequest().getPath());
        return chain.filter(exchange.mutate().request(requestBuilder.build()).build());
    }

    /** 骨架阶段：base64url 解码 JWT payload，正则提取 tid claim（不验签）。失败返回 null，不阻断。 */
    private String extractTidClaim(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length < 2) {
                return null;
            }
            byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
            String payload = new String(decoded, StandardCharsets.UTF_8);
            Matcher m = TID_PATTERN.matcher(payload);
            return m.find() ? m.group(1) : null;
        } catch (Exception e) {
            log.debug("解析 JWT payload 失败（占位，不阻断）: {}", e.getMessage());
            return null;
        }
    }

    @Override
    public int getOrder() {
        return ORDER;
    }
}
