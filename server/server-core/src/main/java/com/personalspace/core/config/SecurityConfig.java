package com.personalspace.core.config;

import com.personalspace.common.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 资源服务器安全配置：JWT 本地验签 + 把 tid claim 写入 TenantContext。
 *
 * <p>鉴权规则：/actuator/** 放行，其余需认证；无 token 返回 401。
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/**").permitAll()
                        .anyRequest().authenticated())
                // JWT 本地验签：jwk-set-uri 指向 SSO（见 application.yml），NimbusJwtDecoder。
                // 通过包装 converter 在验签通过后把 JWT 的 tid claim 写入 TenantContext（tid 为唯一租户凭据）。
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt ->
                        jwt.jwtAuthenticationConverter(this::convertWithTenantContext)));

        // 请求结束清理 TenantContext，防止线程池复用导致跨请求租户泄漏
        http.addFilterAfter(new TenantContextClearFilter(), BasicAuthenticationFilter.class);
        return http.build();
    }

    /**
     * 标准 JwtAuthenticationConverter Bean（配置 authorities / principal claim）。
     * 注意：Spring Security 6.x 中 {@link JwtAuthenticationConverter#convert} 为 final，不可覆盖；
     * 因此通过 {@link #convertWithTenantContext(Jwt)} 包装它，在委托前写入 TenantContext。
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authoritiesConverter = new JwtGrantedAuthoritiesConverter();
        authoritiesConverter.setAuthorityPrefix(""); // 去掉默认 SCOPE_ 前缀，保持 claim 原值

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authoritiesConverter);
        converter.setPrincipalClaimName("sub");
        return converter;
    }

    /** 包装：验签通过后先把 tid 写入 TenantContext，再委托标准 converter 构造 Authentication。 */
    private AbstractAuthenticationToken convertWithTenantContext(Jwt jwt) {
        String tid = jwt.getClaimAsString("tid");
        if (tid != null && !tid.isBlank()) {
            TenantContext.set(tid);
        }
        return jwtAuthenticationConverter().convert(jwt);
    }

    /** 请求结束清理 ThreadLocal，避免线程池复用泄漏上一请求的 tid。 */
    static class TenantContextClearFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest request,
                                        HttpServletResponse response,
                                        FilterChain filterChain)
                throws ServletException, IOException {
            try {
                filterChain.doFilter(request, response);
            } finally {
                TenantContext.clear();
            }
        }
    }
}
