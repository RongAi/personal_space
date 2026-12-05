package com.personalspace.restart.task;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.restart.content.Page;
import com.personalspace.restart.content.PageQuery;
import com.personalspace.restart.error.ApiException;
import com.personalspace.restart.rbac.AppDirectory;
import com.personalspace.restart.service.Actor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    private static final Actor ADMIN = new Actor("admin-sub", "admin", true);
    private static final Actor USER = new Actor("user-sub", "user", false);

    @Mock
    private TaskModuleRepository modules;
    @Mock
    private TaskRepository tasks;
    @Mock
    private TaskExecutionService execution;
    @Mock
    private TaskSchedulerService scheduler;
    @Mock
    private AppDirectory apps;
    @Mock
    private AdminAuditRepository audit;

    private TaskService service;

    @BeforeEach
    void setUp() {
        lenient().when(apps.exists(anyString())).thenReturn(true);
        service = new TaskService(modules, tasks, execution, scheduler, apps, audit,
                new ObjectMapper(), 10);
    }

    // ------------------------------------------------------------------ 任务

    @Test
    void createTaskAutoAssignsModuleAndRegistersSchedule() {
        TaskModule learning = module(1, "learning", "学习成长", "学习,阅读", "BOOK_REVIEW", 10, true);
        when(execution.supportedTypes()).thenReturn(Set.of("NOOP", "BOOK_REVIEW"));
        when(modules.list(isNull(), isNull())).thenReturn(List.of(learning));
        when(modules.taskCounts()).thenReturn(Map.of(1L, 2L));
        when(tasks.create(any(), eq(TaskStatus.ENABLED), eq(1L), eq(AssignMode.AUTO),
                eq(1), anyString(), eq("admin-sub"))).thenReturn(7L);
        ScheduledTask saved = task(7, 1, "learning", TaskStatus.ENABLED, AssignMode.AUTO, 1, 1);
        when(tasks.findById(7)).thenReturn(Optional.of(saved));

        ScheduledTask created = service.createTask(ADMIN, new TaskInput(
                "  每周阅读提醒 ", null, "0 0 9 * * *", "BOOK_REVIEW", null, null, null, null));

        assertEquals(7L, created.id());
        assertEquals("学习成长", created.moduleName());
        verify(scheduler).register(saved);
    }

    @Test
    void createTaskRejectsUnsupportedTypeBeforeTouchingRepository() {
        when(execution.supportedTypes()).thenReturn(Set.of("NOOP"));

        ApiException ex = assertThrows(ApiException.class, () -> service.createTask(ADMIN,
                new TaskInput("任务", "", "0 0 9 * * *", "UNKNOWN_TYPE", null, null, null, null)));

        assertEquals("BAD_REQUEST", ex.code());
        verifyNoInteractions(tasks);
        verifyNoInteractions(modules);
    }

    @Test
    void createTaskRejectsInvalidCronAndParams() {
        when(execution.supportedTypes()).thenReturn(Set.of("NOOP"));

        assertThrows(ApiException.class, () -> service.createTask(ADMIN,
                new TaskInput("任务", "", "bad-cron", "NOOP", null, null, null, null)));
        assertThrows(ApiException.class, () -> service.createTask(ADMIN,
                new TaskInput("任务", "", "0 0 9 * * *", "NOOP", "[1,2]", null, null, null)));
        assertThrows(ApiException.class, () -> service.createTask(ADMIN,
                new TaskInput("任务", "", "0 0 9 * * *", "NOOP", "{not-json}", null, null, null)));
        verifyNoInteractions(tasks);
    }

    @Test
    void createTaskRejectsActorWithoutSubject() {
        Actor anonymous = new Actor("", "", false);
        ApiException ex = assertThrows(ApiException.class, () -> service.createTask(anonymous,
                new TaskInput("任务", "", "0 0 9 * * *", "NOOP", null, null, null, null)));

        assertEquals("FORBIDDEN", ex.code());
        verifyNoInteractions(tasks);
    }

    @Test
    void updateTaskUsesOptimisticVersionAndRefreshesSchedule() {
        when(execution.supportedTypes()).thenReturn(Set.of("NOOP"));
        TaskModule learning = module(1, "learning", "学习成长", "", "NOOP", 10, true);
        when(modules.list(isNull(), isNull())).thenReturn(List.of(learning));
        when(modules.taskCounts()).thenReturn(Map.of(1L, 0L));
        when(tasks.update(eq(7L), eq(3L), any(), eq(TaskStatus.DISABLED), eq(1L),
                eq(AssignMode.AUTO), eq(1), isNull())).thenReturn(1);
        ScheduledTask disabled = task(7, 1, "learning", TaskStatus.DISABLED, AssignMode.AUTO, 1, 4);
        when(tasks.findById(7)).thenReturn(Optional.of(
                task(7, 1, "learning", TaskStatus.ENABLED, AssignMode.AUTO, 1, 3)), Optional.of(disabled));

        ScheduledTask updated = service.updateTask(ADMIN, 7, 3,
                new TaskInput("任务", "", "0 0 9 * * *", "NOOP", "{}", null, "DISABLED", 3L));

        assertEquals(TaskStatus.DISABLED, updated.status());
        verify(scheduler).register(disabled);
    }

    @Test
    void updateTaskVersionMismatchReturnsConflict() {
        when(tasks.findById(7)).thenReturn(Optional.of(task(7, 1, "learning", TaskStatus.ENABLED, AssignMode.AUTO, 1, 1)));
        when(execution.supportedTypes()).thenReturn(Set.of("NOOP"));
        TaskModule learning = module(1, "learning", "学习成长", "", "NOOP", 10, true);
        when(modules.list(isNull(), isNull())).thenReturn(List.of(learning));
        when(modules.taskCounts()).thenReturn(Map.of(1L, 0L));
        when(tasks.update(anyLong(), anyLong(), any(), any(), anyLong(), any(), anyInt(), any()))
                .thenReturn(0);

        ApiException ex = assertThrows(ApiException.class, () -> service.updateTask(ADMIN, 7, 1,
                new TaskInput("任务", "", "0 0 9 * * *", "NOOP", null, null, "ENABLED", 1L)));

        assertEquals("STATUS_CONFLICT", ex.code());
        verify(scheduler, never()).register(any());
    }

    @Test
    void deleteTaskRemovesScheduleAfterRowDeleted() {
        when(tasks.findById(7)).thenReturn(Optional.of(task(7, 1, "learning", TaskStatus.ENABLED, AssignMode.AUTO, 1, 1)));
        when(tasks.delete(7, 1)).thenReturn(1);

        service.deleteTask(ADMIN, 7, 1);

        verify(tasks).delete(7, 1);
        verify(scheduler).unregister(7);
    }

    @Test
    void deleteTaskVersionMismatchKeepsSchedule() {
        when(tasks.findById(7)).thenReturn(Optional.of(task(7, 1, "learning", TaskStatus.ENABLED, AssignMode.AUTO, 1, 1)));
        when(tasks.delete(7, 1)).thenReturn(0);

        assertThrows(ApiException.class, () -> service.deleteTask(ADMIN, 7, 1));

        verify(scheduler, never()).unregister(anyLong());
    }

    @Test
    void listTasksDelegatesFilters() {
        PageQuery query = PageQuery.of(2, 10, "阅读");
        Page<ScheduledTask> page = new Page<>(List.of(), 0, 2, 10);
        when(tasks.list("阅读", TaskStatus.ENABLED, 1L, query)).thenReturn(page);

        assertEquals(page, service.listTasks("阅读", TaskStatus.ENABLED, 1L, query));
    }

    @Test
    void detailIncludesRecentLogs() {
        when(tasks.findById(7)).thenReturn(Optional.of(task(7, 1, "learning", TaskStatus.ENABLED, AssignMode.AUTO, 1, 1)));
        List<TaskLog> logs = List.of(new TaskLog(1, 7, "MANUAL", "SUCCESS", "ok",
                "2026-11-26 09:00:00", "2026-11-26 09:00:00"));
        when(tasks.logs(7, 20)).thenReturn(logs);

        TaskService.TaskDetail detail = service.detail(7);

        assertEquals(1, detail.logs().size());
    }

    @Test
    void runNowUsesManualTrigger() {
        TaskExecutionService.ExecutionResult result = new TaskExecutionService.ExecutionResult(
                7, "SUCCESS", "ok", "2026-11-26 09:00:00", "2026-11-26 09:00:00", null);
        when(execution.run(7, "MANUAL")).thenReturn(result);

        assertEquals(result, service.runNow(ADMIN, 7));
    }

    @Test
    void rebalanceRecomputesBatchAndMovesTasks() {
        TaskModule learning = module(1, "learning", "学习成长", "学习", "BOOK_REVIEW", 10, true);
        when(modules.list(isNull(), isNull())).thenReturn(List.of(learning));
        when(modules.taskCounts()).thenReturn(Map.of(1L, 1L));
        when(tasks.listAuto()).thenReturn(List.of(
                task(7, 1, "learning", TaskStatus.ENABLED, AssignMode.AUTO, 3, 1)));

        TaskService.RebalanceResult result = service.rebalance(ADMIN);

        assertEquals(1, result.total());
        assertEquals(1, result.moved());
        verify(tasks).updateAssignment(7, 1, AssignMode.AUTO, 1);
    }

    // ------------------------------------------------------------------ 模块

    @Test
    void createModuleNormalizesFields() {
        when(modules.create(any())).thenReturn(3L);
        when(modules.findById(3)).thenReturn(Optional.of(new TaskModule(
                3, "learning", "rp-portal", "学习成长", "BUSINESS", "", "▣", "#2e5561", "学习,阅读",
                "BOOK_REVIEW", 100, true, 1, null, null, 0, 0)));

        TaskModule created = service.createModule(ADMIN, new TaskModuleInput(
                "  Learning ", " 学习成长 ", null, null, null, "学习，阅读 学习", "book_review", null, null));

        assertEquals("learning", created.code());
        verify(modules).create(new TaskModuleInput("learning", "学习成长", "", "▣", "#2e5561",
                "学习,阅读", "BOOK_REVIEW", 100, true, "rp-portal", "BUSINESS"));
    }

    @Test
    void createModuleRejectsBadCodeAndColor() {
        assertThrows(ApiException.class, () -> service.createModule(ADMIN,
                new TaskModuleInput("Bad Code", "名称", "", null, null, null, null, null, null)));
        assertThrows(ApiException.class, () -> service.createModule(ADMIN,
                new TaskModuleInput("learning", "名称", "", null, "red", null, null, null, null)));
        verifyNoInteractions(modules);
    }

    @Test
    void deleteModuleBlockedWhenTasksExist() {
        when(modules.findById(1)).thenReturn(Optional.of(
                module(1, "learning", "学习成长", "", "BOOK_REVIEW", 10, true)));
        when(modules.countTasks(1)).thenReturn(3L);

        ApiException ex = assertThrows(ApiException.class, () -> service.deleteModule(ADMIN, 1, 1));

        assertEquals("STATUS_CONFLICT", ex.code());
        verify(modules, never()).delete(anyLong(), anyLong());
    }

    @Test
    void deleteModuleSucceedsWhenEmpty() {
        when(modules.findById(1)).thenReturn(Optional.of(
                module(1, "learning", "学习成长", "", "BOOK_REVIEW", 10, true)));
        when(modules.countTasks(1)).thenReturn(0L);
        when(modules.delete(1, 1)).thenReturn(1);

        service.deleteModule(ADMIN, 1, 1);

        verify(modules).delete(1, 1);
    }

    @Test
    void updateModuleVersionMismatchReturnsConflict() {
        when(modules.findById(1)).thenReturn(Optional.of(
                module(1, "learning", "学习成长", "", "BOOK_REVIEW", 10, true)));
        when(modules.update(eq(1L), eq(2L), any())).thenReturn(0);

        assertThrows(ApiException.class, () -> service.updateModule(ADMIN, 1, 2,
                new TaskModuleInput("learning", "学习成长", "", null, null, null, null, null, null)));
    }

    @Test
    void optionsExposeTypesAndEnabledModules() {
        when(execution.supportedTypes()).thenReturn(Set.of("NOOP", "DB_HEALTH_CHECK"));
        when(modules.list(isNull(), eq(true))).thenReturn(List.of(
                module(1, "learning", "学习成长", "", "BOOK_REVIEW", 10, true)));

        Map<String, Object> options = service.options();

        assertEquals(Set.of("NOOP", "DB_HEALTH_CHECK"),
                Set.copyOf((List<?>) options.get("taskTypes")));
        assertEquals(1, ((List<?>) options.get("modules")).size());
    }

    private static TaskModule module(long id, String code, String name, String keywords,
                                     String taskTypes, int sortOrder, boolean enabled) {
        return new TaskModule(id, code, "rp-portal", name, "BUSINESS", "", "▣", "#2e5561", keywords,
                taskTypes, sortOrder, enabled, 1, "2026-11-26 09:00:00", "2026-11-26 09:00:00", 0, 0);
    }

    private static ScheduledTask task(long id, long moduleId, String moduleCode, TaskStatus status,
                                      AssignMode mode, int batchNo, long version) {
        return new ScheduledTask(id, "任务" + id, "", "0 0 9 * * *", "BOOK_REVIEW", "{}",
                moduleId, moduleCode, "学习成长", status, mode, batchNo,
                null, null, "", null, version, "admin-sub",
                "2026-11-26 09:00:00", "2026-11-26 09:00:00");
    }
}
