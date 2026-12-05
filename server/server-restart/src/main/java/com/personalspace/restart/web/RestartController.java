package com.personalspace.restart.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.personalspace.restart.service.RestartStateService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 重启计划 REST API。
 *
 * <ul>
 *   <li>GET  /api/restart/health  —— 健康检查（含数据库连通性），无需认证</li>
 *   <li>GET  /api/restart/state   —— 读取当前用户全部状态 + 六维配置</li>
 *   <li>PUT  /api/restart/state   —— 整体保存当前用户状态</li>
 *   <li>POST /api/restart/reset   —— 清空当前用户数据并返回默认状态</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/restart")
public class RestartController {

    private static final Logger log = LoggerFactory.getLogger(RestartController.class);

    private final RestartStateService service;

    public RestartController(RestartStateService service) {
        this.service = service;
    }

    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("service", "server-restart");
        body.put("time", OffsetDateTime.now().toString());
        try {
            service.ping();
            body.put("status", "UP");
            body.put("db", "UP");
            return ResponseEntity.ok(body);
        } catch (Exception ex) {
            log.error("健康检查失败：数据库不可用", ex);
            body.put("status", "DOWN");
            body.put("db", "DOWN");
            body.put("message", "数据库不可用");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
        }
    }

    @GetMapping("/state")
    public Map<String, Object> state(@AuthenticationPrincipal Jwt jwt) {
        RestartStateService.Stored stored = service.load(subject(jwt), username(jwt));
        return response(stored, jwt);
    }

    @PutMapping("/state")
    public Map<String, Object> save(@AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode state) {
        if (state == null || !state.isObject()) {
            throw new IllegalArgumentException("state 必须是 JSON 对象");
        }
        RestartStateService.Stored stored = service.save(subject(jwt), username(jwt), state);
        return response(stored, jwt);
    }

    @PostMapping("/reset")
    public Map<String, Object> reset(@AuthenticationPrincipal Jwt jwt) {
        RestartStateService.Stored stored = service.reset(subject(jwt), username(jwt));
        return response(stored, jwt);
    }

    private Map<String, Object> response(RestartStateService.Stored stored, Jwt jwt) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("subject", subject(jwt));
        body.put("username", username(jwt));
        body.put("updatedAt", stored.updatedAt());
        body.put("state", stored.state());
        body.put("scoring", stored.scoring());
        return body;
    }

    private String subject(Jwt jwt) {
        String sub = jwt.getSubject();
        return (sub == null || sub.isBlank()) ? "anonymous" : sub;
    }

    private String username(Jwt jwt) {
        String name = jwt.getClaimAsString("preferred_username");
        if (name == null || name.isBlank()) {
            name = jwt.getSubject();
        }
        return name;
    }
}
