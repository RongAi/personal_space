package com.personalspace.restart.task;

/** 模块创建/编辑入参。 */
public record TaskModuleInput(
        String code,
        String name,
        String description,
        String icon,
        String color,
        String keywords,
        String taskTypes,
        Integer sortOrder,
        Boolean enabled,
        String appCode,
        String moduleType) {

    /** 兼容旧调用：默认归属 rp-portal 的业务模块。 */
    public TaskModuleInput(String code, String name, String description, String icon, String color,
                           String keywords, String taskTypes, Integer sortOrder, Boolean enabled) {
        this(code, name, description, icon, color, keywords, taskTypes, sortOrder, enabled,
                null, null);
    }
}
