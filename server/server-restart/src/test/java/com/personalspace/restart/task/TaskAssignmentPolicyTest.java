package com.personalspace.restart.task;

import com.personalspace.restart.error.ApiException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TaskAssignmentPolicyTest {

    @Test
    void matchesTaskTypeBeforeKeyword() {
        TaskModule system = module(1, "system", "系统运维", "系统,健康检查", "DB_HEALTH_CHECK", 90, true);

        assertTrue(TaskAssignmentPolicy.matches(system, "任意名称", "", "DB_HEALTH_CHECK"));
        assertFalse(TaskAssignmentPolicy.matches(system, "任意名称", "", "CONTENT_AUDIT"));
    }

    @Test
    void matchesKeywordInNameOrDescription() {
        TaskModule learning = module(2, "learning", "学习成长", "学习,阅读", "BOOK_REVIEW", 10, true);

        assertTrue(TaskAssignmentPolicy.matches(learning, "每周阅读提醒", "", "NOOP"));
        assertTrue(TaskAssignmentPolicy.matches(learning, "例行任务", "整理学习笔记", "NOOP"));
        assertFalse(TaskAssignmentPolicy.matches(learning, "例行任务", "", "NOOP"));
    }

    @Test
    void choosesLightestMatchedModuleAndComputesBatch() {
        TaskModule learning = module(1, "learning", "学习成长", "学习", "BOOK_REVIEW", 10, true);
        TaskModule review = module(2, "review", "复盘总结", "学习", "WEEKLY_REPORT", 20, true);
        TaskModule system = module(3, "system", "系统运维", "系统", "NOOP", 90, true);

        TaskAssignmentPolicy.Assignment result = TaskAssignmentPolicy.decide(
                "学习复盘", "每周学习总结", "BOOK_REVIEW",
                null, List.of(learning, review, system),
                Map.of(1L, 9L, 2L, 2L, 3L, 0L), 10);

        // 命中规则的是 learning 与 review；review 负载更轻
        assertEquals(2L, result.moduleId());
        assertEquals(AssignMode.AUTO, result.mode());
        assertEquals(1, result.batchNo());
    }

    @Test
    void secondBatchWhenModuleAlreadyHasFullBatch() {
        TaskModule learning = module(1, "learning", "学习成长", "学习", "BOOK_REVIEW", 10, true);

        TaskAssignmentPolicy.Assignment result = TaskAssignmentPolicy.decide(
                "阅读提醒", "", "BOOK_REVIEW", null, List.of(learning), Map.of(1L, 10L), 10);

        assertEquals(1L, result.moduleId());
        assertEquals(2, result.batchNo());
    }

    @Test
    void fallsBackToLightestEnabledModuleWhenNoRuleMatches() {
        TaskModule learning = module(1, "learning", "学习成长", "学习", "BOOK_REVIEW", 10, true);
        TaskModule fitness = module(2, "fitness", "体能健康", "健身", "FITNESS_CHECKIN", 20, true);

        TaskAssignmentPolicy.Assignment result = TaskAssignmentPolicy.decide(
                "未知任务", "", "NOOP", null, List.of(learning, fitness),
                Map.of(1L, 5L, 2L, 1L), 10);

        assertEquals(2L, result.moduleId());
        assertEquals(AssignMode.AUTO, result.mode());
    }

    @Test
    void ignoresDisabledModuleWhenAutoAssigning() {
        TaskModule disabled = module(1, "learning", "学习成长", "学习", "BOOK_REVIEW", 10, false);
        TaskModule enabled = module(2, "system", "系统运维", "系统", "NOOP", 90, true);

        TaskAssignmentPolicy.Assignment result = TaskAssignmentPolicy.decide(
                "阅读提醒", "", "BOOK_REVIEW", null, List.of(disabled, enabled), Map.of(), 10);

        assertEquals(2L, result.moduleId());
    }

    @Test
    void explicitModuleIsManualButMustBeEnabled() {
        TaskModule learning = module(1, "learning", "学习成长", "学习", "BOOK_REVIEW", 10, true);
        TaskModule fitness = module(2, "fitness", "体能健康", "健身", "FITNESS_CHECKIN", 20, false);

        TaskAssignmentPolicy.Assignment result = TaskAssignmentPolicy.decide(
                "阅读提醒", "", "BOOK_REVIEW", 1L, List.of(learning, fitness), Map.of(1L, 3L), 10);

        assertEquals(1L, result.moduleId());
        assertEquals(AssignMode.MANUAL, result.mode());
        assertEquals(1, result.batchNo());
        assertThrows(ApiException.class, () -> TaskAssignmentPolicy.decide(
                "阅读提醒", "", "BOOK_REVIEW", 2L, List.of(learning, fitness), Map.of(), 10));
        assertThrows(ApiException.class, () -> TaskAssignmentPolicy.decide(
                "阅读提醒", "", "BOOK_REVIEW", 99L, List.of(learning, fitness), Map.of(), 10));
    }

    @Test
    void rejectsWhenNoModuleIsAvailable() {
        assertThrows(ApiException.class, () -> TaskAssignmentPolicy.decide(
                "任务", "", "NOOP", null, List.of(), Map.of(), 10));
        TaskModule disabled = module(1, "learning", "学习成长", "学习", "BOOK_REVIEW", 10, false);
        assertThrows(ApiException.class, () -> TaskAssignmentPolicy.decide(
                "任务", "", "NOOP", null, List.of(disabled), Map.of(), 10));
    }

    @Test
    void distributesBatchAcrossModulesByLoad() {
        List<TaskModule> modules = List.of(
                module(1, "a", "模块A", "", "NOOP", 10, true),
                module(2, "b", "模块B", "", "NOOP", 20, true));
        Map<Long, Long> loads = new java.util.HashMap<>(Map.of(1L, 0L, 2L, 0L));

        long[] decisions = new long[6];
        for (int i = 0; i < 6; i++) {
            TaskAssignmentPolicy.Assignment assignment = TaskAssignmentPolicy.decide(
                    "任务" + i, "", "NOOP", null, modules, loads, 10);
            decisions[i] = assignment.moduleId();
            loads.compute(assignment.moduleId(), (key, value) -> (value == null ? 0 : value) + 1);
        }

        assertEquals(3, java.util.Arrays.stream(decisions).filter(id -> id == 1L).count());
        assertEquals(3, java.util.Arrays.stream(decisions).filter(id -> id == 2L).count());
        assertEquals(3L, loads.get(1L));
        assertEquals(3L, loads.get(2L));
    }

    private static TaskModule module(long id, String code, String name, String keywords,
                                     String taskTypes, int sortOrder, boolean enabled) {
        return new TaskModule(id, code, "rp-portal", name, "BUSINESS", "", "▣", "#2e5561", keywords,
                taskTypes, sortOrder, enabled, 1, null, null, 0, 0);
    }
}
