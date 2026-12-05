package com.personalspace.restart.task;

import com.personalspace.restart.content.Page;
import com.personalspace.restart.content.PageQuery;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** 定时任务与执行日志仓储。 */
@Repository
public class TaskRepository {

    private static final String COLUMNS = """
            t.id, t.name, t.description, t.cron, t.task_type, t.params, t.module_id,
            m.code AS module_code, m.name AS module_name, t.status, t.assign_mode, t.batch_no,
            DATE_FORMAT(t.last_run_at, '%Y-%m-%d %H:%i:%s') AS last_run_at, t.last_status, t.last_message,
            DATE_FORMAT(t.next_run_at, '%Y-%m-%d %H:%i:%s') AS next_run_at,
            t.version, t.created_by,
            DATE_FORMAT(t.created_at, '%Y-%m-%d %H:%i:%s') AS created_at,
            DATE_FORMAT(t.updated_at, '%Y-%m-%d %H:%i:%s') AS updated_at
            """;

    private final JdbcTemplate jdbc;

    public TaskRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Page<ScheduledTask> list(String q, TaskStatus status, Long moduleId, PageQuery page) {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            where.append(" AND (t.name LIKE ? OR t.description LIKE ? OR t.task_type LIKE ?)");
            String pattern = "%" + q.trim() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null) {
            where.append(" AND t.status = ?");
            args.add(status.name());
        }
        if (moduleId != null) {
            where.append(" AND t.module_id = ?");
            args.add(moduleId);
        }
        Long total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM rb_task t" + where, Long.class, args.toArray());
        List<Object> queryArgs = new ArrayList<>(args);
        queryArgs.add(page.size());
        queryArgs.add(page.offset());
        List<ScheduledTask> items = jdbc.query("SELECT " + COLUMNS + " FROM rb_task t "
                        + "JOIN rb_module m ON m.id = t.module_id" + where
                        + " ORDER BY t.updated_at DESC, t.id DESC LIMIT ? OFFSET ?",
                mapper(), queryArgs.toArray());
        return new Page<>(items, total == null ? 0 : total, page.page(), page.size());
    }

    public Optional<ScheduledTask> findById(long id) {
        List<ScheduledTask> rows = jdbc.query("SELECT " + COLUMNS + " FROM rb_task t "
                + "JOIN rb_module m ON m.id = t.module_id WHERE t.id = ?", mapper(), id);
        return rows.stream().findFirst();
    }

    /** 供启动时注册调度使用：只取启用任务。 */
    public List<ScheduledTask> listEnabled() {
        return jdbc.query("SELECT " + COLUMNS + " FROM rb_task t "
                + "JOIN rb_module m ON m.id = t.module_id WHERE t.status = 'ENABLED' ORDER BY t.id",
                mapper());
    }

    /** 供批量重分配使用：全部自动归属任务。 */
    public List<ScheduledTask> listAuto() {
        return jdbc.query("SELECT " + COLUMNS + " FROM rb_task t "
                + "JOIN rb_module m ON m.id = t.module_id WHERE t.assign_mode = 'AUTO' ORDER BY t.id",
                mapper());
    }

    public long create(TaskInput input, TaskStatus status, long moduleId, AssignMode mode,
                       int batchNo, String nextRunAt, String createdBy) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO rb_task(name, description, cron, task_type, params, module_id,
                                        status, assign_mode, batch_no, next_run_at, version, created_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, input.name());
            ps.setString(2, input.description());
            ps.setString(3, input.cron());
            ps.setString(4, input.taskType());
            ps.setString(5, input.params());
            ps.setLong(6, moduleId);
            ps.setString(7, status.name());
            ps.setString(8, mode.name());
            ps.setInt(9, batchNo);
            ps.setString(10, nextRunAt);
            ps.setString(11, createdBy);
            return ps;
        }, keys);
        Number key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("任务创建后未返回主键");
        }
        return key.longValue();
    }

    public int update(long id, long version, TaskInput input, TaskStatus status, long moduleId,
                      AssignMode mode, int batchNo, String nextRunAt) {
        return jdbc.update("""
                        UPDATE rb_task
                        SET name = ?, description = ?, cron = ?, task_type = ?, params = ?,
                            module_id = ?, status = ?, assign_mode = ?, batch_no = ?, next_run_at = ?,
                            version = version + 1
                        WHERE id = ? AND version = ?
                        """,
                input.name(), input.description(), input.cron(), input.taskType(), input.params(),
                moduleId, status.name(), mode.name(), batchNo, nextRunAt, id, version);
    }

    public int delete(long id, long version) {
        return jdbc.update("DELETE FROM rb_task WHERE id = ? AND version = ?", id, version);
    }

    public int updateAssignment(long id, long moduleId, AssignMode mode, int batchNo) {
        return jdbc.update("""
                UPDATE rb_task SET module_id = ?, assign_mode = ?, batch_no = ?, version = version + 1
                WHERE id = ?
                """, moduleId, mode.name(), batchNo, id);
    }

    public void recordRun(long id, String status, String message, String lastRunAt, String nextRunAt) {
        jdbc.update("""
                UPDATE rb_task
                SET last_run_at = ?, last_status = ?, last_message = ?, next_run_at = ?
                WHERE id = ?
                """, lastRunAt, status, message, nextRunAt, id);
    }

    public void insertLog(long taskId, String triggerType, String status, String message,
                          String startedAt, String finishedAt) {
        jdbc.update("""
                INSERT INTO rb_task_log(task_id, trigger_type, status, message, started_at, finished_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """, taskId, triggerType, status, message, startedAt, finishedAt);
    }

    public List<TaskLog> logs(long taskId, int limit) {
        int safeLimit = Math.max(1, Math.min(100, limit));
        return jdbc.query("""
                        SELECT id, task_id, trigger_type, status, message,
                               DATE_FORMAT(started_at, '%Y-%m-%d %H:%i:%s') AS started_at,
                               DATE_FORMAT(finished_at, '%Y-%m-%d %H:%i:%s') AS finished_at
                        FROM rb_task_log WHERE task_id = ? ORDER BY id DESC LIMIT ?
                        """,
                (rs, rowNum) -> new TaskLog(
                        rs.getLong("id"),
                        rs.getLong("task_id"),
                        rs.getString("trigger_type"),
                        rs.getString("status"),
                        rs.getString("message"),
                        rs.getString("started_at"),
                        rs.getString("finished_at")),
                taskId, safeLimit);
    }

    private RowMapper<ScheduledTask> mapper() {
        return (rs, rowNum) -> new ScheduledTask(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getString("cron"),
                rs.getString("task_type"),
                rs.getString("params"),
                rs.getLong("module_id"),
                rs.getString("module_code"),
                rs.getString("module_name"),
                TaskStatus.valueOf(rs.getString("status")),
                AssignMode.valueOf(rs.getString("assign_mode")),
                rs.getInt("batch_no"),
                rs.getString("last_run_at"),
                rs.getString("last_status"),
                rs.getString("last_message"),
                rs.getString("next_run_at"),
                rs.getLong("version"),
                rs.getString("created_by"),
                rs.getString("created_at"),
                rs.getString("updated_at"));
    }
}
