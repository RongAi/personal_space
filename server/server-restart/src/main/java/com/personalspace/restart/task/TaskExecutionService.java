package com.personalspace.restart.task;

import com.personalspace.restart.error.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 任务执行器：按任务类型分发到受支持的内置处理器，并落库执行日志与最近运行结果。
 *
 * <p>内置处理器均为本地只读或轻量操作，不访问外部网络，便于在管理端“立即执行”做功能验证。</p>
 */
@Service
public class TaskExecutionService {

    private static final Logger log = LoggerFactory.getLogger(TaskExecutionService.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter SQL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public interface TaskHandler {
        String run(ScheduledTask task);
    }

    public record ExecutionResult(long taskId, String status, String message,
                                  String startedAt, String finishedAt, String nextRunAt) {
    }

    private final TaskRepository tasks;
    private final Map<String, TaskHandler> handlers;

    public TaskExecutionService(TaskRepository tasks, JdbcTemplate jdbc) {
        this.tasks = tasks;
        Map<String, TaskHandler> registry = new LinkedHashMap<>();
        registry.put("NOOP", task -> "示例任务执行完成");
        registry.put("DB_HEALTH_CHECK", task -> {
            Integer one = jdbc.queryForObject("SELECT 1", Integer.class);
            if (one == null || one != 1) {
                throw new IllegalStateException("数据库连通性探测返回异常");
            }
            return "数据库连通性正常";
        });
        registry.put("MODULE_SUMMARY", task -> {
            Long total = jdbc.queryForObject("SELECT COUNT(*) FROM rb_task", Long.class);
            Long enabled = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM rb_task WHERE status = 'ENABLED'", Long.class);
            Long modules = jdbc.queryForObject("SELECT COUNT(*) FROM rb_module", Long.class);
            return "模块 " + (modules == null ? 0 : modules)
                    + " 个，任务 " + (total == null ? 0 : total)
                    + " 个，启用 " + (enabled == null ? 0 : enabled) + " 个";
        });
        this.handlers = Map.copyOf(registry);
    }

    public Set<String> supportedTypes() {
        return handlers.keySet();
    }

    /** 立即执行一次；{@code triggerType} 为 SCHEDULE 或 MANUAL。 */
    public ExecutionResult run(long taskId, String triggerType) {
        ScheduledTask task = tasks.findById(taskId)
                .orElseThrow(() -> ApiException.notFound("定时任务不存在"));
        String type = task.taskType() == null ? "" : task.taskType().trim().toUpperCase(Locale.ROOT);
        TaskHandler handler = handlers.get(type);
        String startedAt = now();
        String status;
        String message;
        try {
            if (handler == null) {
                throw new IllegalStateException("不支持的任务类型：" + type);
            }
            message = handler.run(task);
            status = "SUCCESS";
        } catch (Exception ex) {
            status = "FAILED";
            message = trim("执行失败：" + (ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage()));
            log.warn("定时任务执行失败：id={} type={}", taskId, type, ex);
        }
        String finishedAt = now();
        String nextRunAt = task.status() == TaskStatus.ENABLED
                ? TaskCron.nextRun(task.cron(), LocalDateTime.now(ZONE))
                : null;
        tasks.insertLog(taskId, triggerType, status, message, startedAt, finishedAt);
        tasks.recordRun(taskId, status, message, startedAt, nextRunAt);
        return new ExecutionResult(taskId, status, message, startedAt, finishedAt, nextRunAt);
    }

    private static String now() {
        return LocalDateTime.now(ZONE).format(SQL);
    }

    private static String trim(String value) {
        return value.length() <= 500 ? value : value.substring(0, 500);
    }

    /** 供测试与其他组件只读获取处理器类型。 */
    List<String> handlerTypes() {
        return List.copyOf(handlers.keySet());
    }
}
