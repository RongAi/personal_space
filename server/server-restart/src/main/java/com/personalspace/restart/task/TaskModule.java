package com.personalspace.restart.task;

/**
 * 业务模块。
 *
 * <p>{@code keywords} 与 {@code taskTypes} 是预设的归属规则：任务类型命中 taskTypes，
 * 或任务名称/说明命中 keywords 时，即可成为该任务的候选模块。</p>
 */
public record TaskModule(
        long id,
        String code,
        String appCode,
        String name,
        String moduleType,
        String description,
        String icon,
        String color,
        String keywords,
        String taskTypes,
        int sortOrder,
        boolean enabled,
        long version,
        String createdAt,
        String updatedAt,
        long taskCount,
        long enabledTaskCount) {
}
