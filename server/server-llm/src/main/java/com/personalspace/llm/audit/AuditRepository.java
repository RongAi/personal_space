package com.personalspace.llm.audit;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Types;

/**
 * 管理审计只追加写入。
 */
@Repository
public class AuditRepository {

    private final JdbcTemplate jdbc;

    public AuditRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(String action, Long channelId, String actorSubject, String actorUsername,
                       String detailJson, String clientIp) {
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO llm_admin_audit
                        (action, channel_id, actor_subject, actor_username, detail_json, client_ip)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """);
            ps.setString(1, action);
            if (channelId == null) {
                ps.setNull(2, Types.BIGINT);
            } else {
                ps.setLong(2, channelId);
            }
            ps.setString(3, actorSubject);
            ps.setString(4, actorUsername);
            if (detailJson == null) {
                ps.setNull(5, Types.VARCHAR);
            } else {
                ps.setString(5, detailJson);
            }
            if (clientIp == null) {
                ps.setNull(6, Types.VARCHAR);
            } else {
                ps.setString(6, clientIp);
            }
            return ps;
        });
    }
}
