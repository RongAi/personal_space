package com.personalspace.restart.task;

/**
 * 定时任务创建/编辑入参。
 *
 * <p>{@code moduleId} 为空时按模块预设规则自动分批归属；指定时视为人工指定。
 * {@code version} 仅编辑时使用，用于乐观锁。</p>
 */
public record TaskInput(
        String name,
        String description,
        String cron,
        String taskType,
        String params,
        Long moduleId,
        String status,
        Long version) {
}
