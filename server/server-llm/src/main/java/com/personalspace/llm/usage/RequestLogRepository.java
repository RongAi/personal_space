package com.personalspace.llm.usage;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Types;

/**
 * 调用日志只追加写入与基础计数。
 */
@Repository
public class RequestLogRepository {

    private final JdbcTemplate jdbc;

    public RequestLogRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(RequestLogEntry entry) {
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO llm_request_log
                        (request_id, channel_id, subject, username, endpoint, model, stream, status,
                         http_status, error_code, prompt_tokens, completion_tokens, total_tokens,
                         latency_ms, attempt, client_ip, prompt_digest, prompt_chars, prompt_preview)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """);
            int index = 1;
            ps.setString(index++, entry.requestId());
            ps.setLong(index++, entry.channelId());
            ps.setString(index++, entry.subject());
            ps.setString(index++, entry.username());
            ps.setString(index++, entry.endpoint());
            ps.setString(index++, entry.model());
            ps.setInt(index++, entry.stream() ? 1 : 0);
            ps.setString(index++, entry.status());
            setInteger(ps, index++, entry.httpStatus());
            setString(ps, index++, entry.errorCode());
            setInteger(ps, index++, entry.promptTokens());
            setInteger(ps, index++, entry.completionTokens());
            setInteger(ps, index++, entry.totalTokens());
            ps.setInt(index++, entry.latencyMs());
            ps.setInt(index++, entry.attempt());
            setString(ps, index++, entry.clientIp());
            setString(ps, index++, entry.promptDigest());
            setInteger(ps, index++, entry.promptChars());
            setString(ps, index, entry.promptPreview());
            return ps;
        });
    }

    public long countByChannel(long channelId) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM llm_request_log WHERE channel_id = ?", Long.class, channelId);
        return count == null ? 0 : count;
    }

    private static void setString(PreparedStatement ps, int index, String value) throws java.sql.SQLException {
        if (value == null) {
            ps.setNull(index, Types.VARCHAR);
        } else {
            ps.setString(index, value);
        }
    }

    private static void setInteger(PreparedStatement ps, int index, Integer value) throws java.sql.SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }
}
