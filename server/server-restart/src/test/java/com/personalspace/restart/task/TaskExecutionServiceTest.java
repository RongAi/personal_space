package com.personalspace.restart.task;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskExecutionServiceTest {

    @Mock
    private TaskRepository tasks;
    @Mock
    private JdbcTemplate jdbc;

    private TaskExecutionService execution;

    @BeforeEach
    void setUp() {
        execution = new TaskExecutionService(tasks, jdbc);
    }

    @Test
    void noopTaskSucceedsAndPersistsLogAndLastRun() {
        when(tasks.findById(7)).thenReturn(Optional.of(task("NOOP", TaskStatus.ENABLED)));

        TaskExecutionService.ExecutionResult result = execution.run(7, "MANUAL");

        assertEquals("SUCCESS", result.status());
        assertEquals("示例任务执行完成", result.message());
        verify(tasks).insertLog(eq(7L), eq("MANUAL"), eq("SUCCESS"), eq("示例任务执行完成"),
                anyString(), anyString());
        verify(tasks).recordRun(eq(7L), eq("SUCCESS"), eq("示例任务执行完成"), anyString(), anyString());
    }

    @Test
    void unknownTypeFailsWithoutThrowing() {
        when(tasks.findById(7)).thenReturn(Optional.of(task("UNKNOWN", TaskStatus.ENABLED)));

        TaskExecutionService.ExecutionResult result = execution.run(7, "MANUAL");

        assertEquals("FAILED", result.status());
        assertTrue(result.message().contains("不支持的任务类型"));
        verify(tasks).insertLog(eq(7L), eq("MANUAL"), eq("FAILED"), anyString(),
                anyString(), anyString());
    }

    @Test
    void databaseHealthCheckUsesRealQuery() {
        when(tasks.findById(7)).thenReturn(Optional.of(task("DB_HEALTH_CHECK", TaskStatus.ENABLED)));
        when(jdbc.queryForObject("SELECT 1", Integer.class)).thenReturn(1);

        TaskExecutionService.ExecutionResult result = execution.run(7, "SCHEDULE");

        assertEquals("SUCCESS", result.status());
        assertEquals("数据库连通性正常", result.message());
    }

    @Test
    void databaseHealthCheckFailureIsRecordedAsFailed() {
        when(tasks.findById(7)).thenReturn(Optional.of(task("DB_HEALTH_CHECK", TaskStatus.ENABLED)));
        when(jdbc.queryForObject("SELECT 1", Integer.class)).thenThrow(new IllegalStateException("连接失败"));

        TaskExecutionService.ExecutionResult result = execution.run(7, "MANUAL");

        assertEquals("FAILED", result.status());
        assertTrue(result.message().contains("连接失败"));
    }

    @Test
    void disabledTaskHasNoNextRun() {
        when(tasks.findById(7)).thenReturn(Optional.of(task("NOOP", TaskStatus.DISABLED)));

        TaskExecutionService.ExecutionResult result = execution.run(7, "MANUAL");

        assertEquals(null, result.nextRunAt());
        verify(tasks).recordRun(eq(7L), eq("SUCCESS"), anyString(), anyString(), isNull());
    }

    @Test
    void exposesSupportedTypes() {
        assertTrue(execution.supportedTypes().containsAll(
                java.util.Set.of("NOOP", "DB_HEALTH_CHECK", "MODULE_SUMMARY")));
    }

    private static ScheduledTask task(String type, TaskStatus status) {
        return new ScheduledTask(7, "任务", "", "0 0 9 * * *", type, "{}",
                1, "learning", "学习成长", status, AssignMode.AUTO, 1,
                null, null, "", null, 1, "admin-sub",
                "2026-11-26 09:00:00", "2026-11-26 09:00:00");
    }
}
