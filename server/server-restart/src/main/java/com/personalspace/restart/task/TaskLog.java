package com.personalspace.restart.task;

/** 任务执行日志。 */
public record TaskLog(
        long id,
        long taskId,
        String triggerType,
        String status,
        String message,
        String startedAt,
        String finishedAt) {
}
