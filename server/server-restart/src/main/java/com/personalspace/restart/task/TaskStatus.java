package com.personalspace.restart.task;

import com.personalspace.restart.error.ApiException;

/** 定时任务状态。 */
public enum TaskStatus {
    ENABLED,
    DISABLED;

    public static TaskStatus parse(String value) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("status 不能为空");
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("status 仅支持 ENABLED 或 DISABLED");
        }
    }
}
