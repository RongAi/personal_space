package com.personalspace.restart.task;

/** 定时任务及其归属模块的展示视图。 */
public record ScheduledTask(
        long id,
        String name,
        String description,
        String cron,
        String taskType,
        String params,
        long moduleId,
        String moduleCode,
        String moduleName,
        TaskStatus status,
        AssignMode assignMode,
        int batchNo,
        String lastRunAt,
        String lastStatus,
        String lastMessage,
        String nextRunAt,
        long version,
        String createdBy,
        String createdAt,
        String updatedAt) {
}
