package com.personalspace.llm.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.llm.directory.DirectoryService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 资源服务器安全配置：JWT 本地验签（JWKS 指向 SSO），无状态，健康检查放行。
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final DirectoryService directory;
    private final ObjectMapper mapper;
    private final LlmProperties properties;

    public SecurityConfig(DirectoryService directory, ObjectMapper mapper, LlmProperties properties) {
        this.directory = directory;
        this.mapper = mapper;
        this.properties = properties;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, ex) ->
                                writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "UNAUTHORIZED", "需要有效 JWT"))
                        .accessDeniedHandler((request, response, ex) ->
                                writeError(response, HttpServletResponse.SC_FORBIDDEN, "FORBIDDEN", "没有访问权限")))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/llm/health", "/actuator/health").permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                .addFilterAfter(new LlmAdminFilter(directory, mapper, properties), BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    private void writeError(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message);
        mapper.writeValue(response.getWriter(), body);
    }
}
