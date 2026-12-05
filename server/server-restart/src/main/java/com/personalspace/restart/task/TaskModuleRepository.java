package com.personalspace.restart.task;

import com.personalspace.restart.error.ApiException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 业务模块仓储。 */
@Repository
public class TaskModuleRepository {

    private static final String COLUMNS = """
            m.id, m.code, m.app_code, m.name, m.module_type, m.description, m.icon, m.color,
            m.keywords, m.task_types, m.sort_order, m.enabled, m.version,
            DATE_FORMAT(m.created_at, '%Y-%m-%d %H:%i:%s') AS created_at,
            DATE_FORMAT(m.updated_at, '%Y-%m-%d %H:%i:%s') AS updated_at,
            (SELECT COUNT(*) FROM rb_task t WHERE t.module_id = m.id) AS task_count,
            (SELECT COUNT(*) FROM rb_task t WHERE t.module_id = m.id AND t.status = 'ENABLED') AS enabled_task_count
            """;

    private final JdbcTemplate jdbc;

    public TaskModuleRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<TaskModule> list(String q, Boolean enabled) {
        StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + " FROM rb_module m WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            sql.append(" AND (m.code LIKE ? OR m.name LIKE ? OR m.description LIKE ?)");
            String pattern = "%" + q.trim() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (enabled != null) {
            sql.append(" AND m.enabled = ?");
            args.add(enabled ? 1 : 0);
        }
        sql.append(" ORDER BY m.sort_order, m.id");
        return jdbc.query(sql.toString(), mapper(), args.toArray());
    }

    public Optional<TaskModule> findById(long id) {
        List<TaskModule> rows = jdbc.query("SELECT " + COLUMNS + " FROM rb_module m WHERE m.id = ?",
                mapper(), id);
        return rows.stream().findFirst();
    }

    public Optional<TaskModule> findByCode(String code) {
        List<TaskModule> rows = jdbc.query("SELECT " + COLUMNS + " FROM rb_module m WHERE m.code = ?",
                mapper(), code);
        return rows.stream().findFirst();
    }

    public Map<Long, Long> taskCounts() {
        Map<Long, Long> counts = new LinkedHashMap<>();
        jdbc.query("SELECT module_id, COUNT(*) AS total FROM rb_task GROUP BY module_id",
                rs -> {
                    counts.put(rs.getLong("module_id"), rs.getLong("total"));
                });
        return counts;
    }

    public long countTasks(long moduleId) {
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM rb_task WHERE module_id = ?", Long.class, moduleId);
        return total == null ? 0 : total;
    }

    /** 应用被模块引用时禁止删除应用。 */
    public long countByApp(String appCode) {
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM rb_module WHERE app_code = ?", Long.class, appCode);
        return total == null ? 0 : total;
    }

    public long create(TaskModuleInput input) {
        KeyHolder keys = new GeneratedKeyHolder();
        try {
            jdbc.update(connection -> {
                PreparedStatement ps = connection.prepareStatement("""
                        INSERT INTO rb_module(code, app_code, name, module_type, description, icon, color,
                                              keywords, task_types, sort_order, enabled, version)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
                        """, Statement.RETURN_GENERATED_KEYS);
                ps.setString(1, input.code());
                ps.setString(2, input.appCode());
                ps.setString(3, input.name());
                ps.setString(4, input.moduleType());
                ps.setString(5, input.description());
                ps.setString(6, input.icon());
                ps.setString(7, input.color());
                ps.setString(8, input.keywords());
                ps.setString(9, input.taskTypes());
                ps.setInt(10, input.sortOrder());
                ps.setBoolean(11, input.enabled());
                return ps;
            }, keys);
        } catch (DuplicateKeyException ex) {
            throw ApiException.badRequest("模块编码已存在");
        }
        Number key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("模块创建后未返回主键");
        }
        return key.longValue();
    }

    public int update(long id, long version, TaskModuleInput input) {
        try {
            return jdbc.update("""
                            UPDATE rb_module
                            SET code = ?, app_code = ?, name = ?, module_type = ?, description = ?,
                                icon = ?, color = ?, keywords = ?, task_types = ?, sort_order = ?,
                                enabled = ?, version = version + 1
                            WHERE id = ? AND version = ?
                            """,
                    input.code(), input.appCode(), input.name(), input.moduleType(),
                    input.description(), input.icon(), input.color(),
                    input.keywords(), input.taskTypes(), input.sortOrder(), input.enabled(), id, version);
        } catch (DuplicateKeyException ex) {
            throw ApiException.badRequest("模块编码已存在");
        }
    }

    public int delete(long id, long version) {
        return jdbc.update("DELETE FROM rb_module WHERE id = ? AND version = ?", id, version);
    }

    private RowMapper<TaskModule> mapper() {
        return (rs, rowNum) -> new TaskModule(
                rs.getLong("id"),
                rs.getString("code"),
                rs.getString("app_code"),
                rs.getString("name"),
                rs.getString("module_type"),
                rs.getString("description"),
                rs.getString("icon"),
                rs.getString("color"),
                rs.getString("keywords"),
                rs.getString("task_types"),
                rs.getInt("sort_order"),
                rs.getBoolean("enabled"),
                rs.getLong("version"),
                rs.getString("created_at"),
                rs.getString("updated_at"),
                rs.getLong("task_count"),
                rs.getLong("enabled_task_count"));
    }
}
