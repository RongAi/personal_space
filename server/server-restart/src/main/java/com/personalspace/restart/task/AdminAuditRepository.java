package com.personalspace.restart.task;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.restart.service.Actor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** 管理端关键变更审计（reboot_core.rb_admin_audit）；审计失败不阻断业务。 */
@Component
public class AdminAuditRepository {

    private static final Logger log = LoggerFactory.getLogger(AdminAuditRepository.class);

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public AdminAuditRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public void record(Actor actor, String action, String targetType, String targetId,
                       Map<String, Object> detail) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("targetType", targetType);
        payload.put("targetId", targetId);
        if (detail != null) {
            payload.putAll(detail);
        }
        try {
            jdbc.update("""
                    INSERT INTO rb_admin_audit (tenant_id, actor, action, target_type, target_id, detail)
                    VALUES ('t_personal', ?, ?, ?, ?, ?)
                    """, actor == null ? "system" : actor.subject(), action, targetType, targetId,
                    mapper.writeValueAsString(payload));
        } catch (DataAccessException | JsonProcessingException ex) {
            log.warn("管理端审计写入失败: action={}, target={}:{}", action, targetType, targetId, ex);
        }
    }
}
