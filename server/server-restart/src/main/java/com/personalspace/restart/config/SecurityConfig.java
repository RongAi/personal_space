package com.personalspace.restart.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.restart.directory.DirectoryService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;

import java.io.IOException;
import java.util.Map;

/**
 * 资源服务器安全配置：JWT 本地验签（JWKS 指向 SSO），无状态，健康检查放行。
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final DirectoryService directory;
    private final ObjectMapper mapper;

    public SecurityConfig(DirectoryService directory, ObjectMapper mapper) {
        this.directory = directory;
        this.mapper = mapper;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            @Value("${restart.rbac.enforce:false}") boolean rbacEnforce)
            throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, ex) ->
                                writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "UNAUTHORIZED", "需要有效 JWT"))
                        .accessDeniedHandler((request, response, ex) ->
                                writeError(response, HttpServletResponse.SC_FORBIDDEN, "FORBIDDEN", "没有访问权限")))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/restart/health", "/actuator/health").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .addFilterAfter(new AdminAuthorizationFilter(directory, mapper, rbacEnforce),
                        BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    private void writeError(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        mapper.writeValue(response.getWriter(), Map.of("code", code, "message", message));
    }
}
