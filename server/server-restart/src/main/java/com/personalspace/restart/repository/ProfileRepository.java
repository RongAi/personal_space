package com.personalspace.restart.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 「我的现状」档案访问层。
 *
 * <p>所有 SQL 强制带 subject，数据库层不提供跨用户查询入口。</p>
 */
@Repository
public class ProfileRepository {

    private final JdbcTemplate jdbc;

    public ProfileRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record Stored(
            String payloadJson,
            int completeness,
            String stage,
            long version,
            String updatedAt
    ) {
    }

    public Optional<Stored> find(String subject) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT payload, completeness, stage, version, "
                        + "DATE_FORMAT(updated_at, '%Y-%m-%d %H:%i:%s') AS ts "
                        + "FROM rb_profile WHERE subject = ?",
                subject);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Object> row = rows.get(0);
        return Optional.of(new Stored(
                String.valueOf(row.get("payload")),
                ((Number) row.get("completeness")).intValue(),
                String.valueOf(row.get("stage")),
                ((Number) row.get("version")).longValue(),
                row.get("ts") == null ? null : String.valueOf(row.get("ts"))
        ));
    }

    public void insert(String subject, String payload, int completeness, String stage) {
        jdbc.update("INSERT INTO rb_profile(subject, payload, completeness, stage) VALUES(?, ?, ?, ?)",
                subject, payload, completeness, stage);
    }

    public int update(String subject, String payload, int completeness, String stage, long expectedVersion) {
        return jdbc.update("UPDATE rb_profile SET payload = ?, completeness = ?, stage = ?, "
                        + "version = version + 1 WHERE subject = ? AND version = ?",
                payload, completeness, stage, subject, expectedVersion);
    }

    public void delete(String subject) {
        jdbc.update("DELETE FROM rb_profile WHERE subject = ?", subject);
    }
}
