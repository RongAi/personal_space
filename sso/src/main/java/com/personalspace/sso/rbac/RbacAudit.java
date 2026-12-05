package com.personalspace.sso.rbac;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** 与业务写操作同事务落地审计事件（audit_outbox），payload 不含密钥明文。 */
@Component
public class RbacAudit {

    private static final String TENANT_ID = "t_personal";

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public RbacAudit(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public void record(String actor, String action, String targetType, String targetId,
                       Map<String, Object> detail) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("targetType", targetType);
        payload.put("targetId", targetId);
        payload.put("detail", detail == null ? Map.of() : detail);
        jdbc.update("""
                INSERT INTO audit_outbox
                    (tenant_id, trace_id, actor, action, result, risk_flags, payload, status, created_by)
                VALUES (?, ?, ?, ?, 'success', '', ?, 'pending', ?)
                """, TENANT_ID, UUID.randomUUID().toString(), normalizeActor(actor),
                action, json(payload), normalizeActor(actor));
    }

    private String json(Map<String, Object> payload) {
        try {
            return mapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("审计事件序列化失败", ex);
        }
    }

    static String normalizeActor(String actor) {
        return actor == null || actor.isBlank() ? "server-restart" : actor.trim();
    }
}
