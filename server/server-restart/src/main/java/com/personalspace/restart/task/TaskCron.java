package com.personalspace.restart.task;

import com.personalspace.restart.error.ApiException;
import org.springframework.scheduling.support.CronExpression;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** cron 校验与下次执行时间计算。 */
public final class TaskCron {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter SQL = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private TaskCron() {
    }

    public static String normalize(String cron) {
        if (cron == null || cron.isBlank()) {
            throw ApiException.badRequest("cron 不能为空");
        }
        String normalized = cron.trim();
        if (normalized.length() > 64) {
            throw ApiException.badRequest("cron 最长 64 个字符");
        }
        try {
            CronExpression.parse(normalized);
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("cron 表达式不合法，请使用 秒 分 时 日 月 周 六段格式");
        }
        return normalized;
    }

    /** 返回下一次执行时间，格式与数据库 DATETIME 一致；无后续时间时返回 null。 */
    public static String nextRun(String cron, LocalDateTime from) {
        CronExpression expression = CronExpression.parse(cron);
        LocalDateTime next = expression.next(from.atZone(ZONE).withNano(0)).toLocalDateTime();
        return next == null ? null : next.format(SQL);
    }

    public static String nextRun(String cron) {
        return nextRun(cron, LocalDateTime.now(ZONE));
    }
}
