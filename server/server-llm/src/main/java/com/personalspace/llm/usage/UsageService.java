package com.personalspace.llm.usage;

import com.personalspace.llm.error.ApiException;
import com.personalspace.llm.error.Codes;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 用量聚合与调用明细查询。
 */
@Service
public class UsageService {

    private static final Set<String> STATUSES = Set.of("SUCCESS", "ERROR", "CLIENT_ABORTED");

    private final JdbcTemplate jdbc;

    public UsageService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public UsageSummary summary(LocalDate from, LocalDate to, Long channelId) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(6) : from;
        if (start.isAfter(end)) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "开始日期不能晚于结束日期");
        }
        if (end.toEpochDay() - start.toEpochDay() > 366) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "查询区间不能超过 366 天");
        }
        LocalDateTime fromTs = start.atStartOfDay();
        LocalDateTime toTs = end.plusDays(1).atStartOfDay();

        StringBuilder where = new StringBuilder(" WHERE created_at >= ? AND created_at < ?");
        List<Object> args = new ArrayList<>();
        args.add(fromTs);
        args.add(toTs);
        if (channelId != null) {
            where.append(" AND channel_id = ?");
            args.add(channelId);
        }

        Map<String, Object> totals = jdbc.queryForMap("""
                SELECT COUNT(*) AS calls,
                       COALESCE(SUM(CASE WHEN status = 'SUCCESS' THEN 1 ELSE 0 END), 0) AS success_calls,
                       COALESCE(SUM(CASE WHEN status <> 'SUCCESS' THEN 1 ELSE 0 END), 0) AS failed_calls,
                       COALESCE(SUM(COALESCE(prompt_tokens, 0)), 0) AS prompt_tokens,
                       COALESCE(SUM(COALESCE(completion_tokens, 0)), 0) AS completion_tokens,
                       COALESCE(AVG(latency_ms), 0) AS avg_latency
                FROM llm_request_log
                """ + where, args.toArray());

        long totalCalls = number(totals.get("calls"));
        long successCalls = number(totals.get("success_calls"));
        long failedCalls = number(totals.get("failed_calls"));
        long promptTokens = number(totals.get("prompt_tokens"));
        long completionTokens = number(totals.get("completion_tokens"));
        long avgLatency = number(totals.get("avg_latency"));

        List<Integer> latencies = jdbc.queryForList(
                "SELECT latency_ms FROM llm_request_log" + where + " ORDER BY latency_ms ASC",
                Integer.class, args.toArray());
        long p95 = 0;
        if (!latencies.isEmpty()) {
            int index = (int) Math.ceil(latencies.size() * 0.95) - 1;
            index = Math.max(0, Math.min(index, latencies.size() - 1));
            p95 = latencies.get(index);
        }

        List<UsageSummary.DayUsage> byDay = jdbc.query("""
                SELECT DATE_FORMAT(created_at, '%Y-%m-%d') AS day,
                       COUNT(*) AS calls,
                       COALESCE(SUM(CASE WHEN status <> 'SUCCESS' THEN 1 ELSE 0 END), 0) AS failures,
                       COALESCE(SUM(COALESCE(prompt_tokens, 0)), 0) AS prompt_tokens,
                       COALESCE(SUM(COALESCE(completion_tokens, 0)), 0) AS completion_tokens
                FROM llm_request_log
                """ + where + " GROUP BY DATE_FORMAT(created_at, '%Y-%m-%d') ORDER BY day ASC",
                (rs, rowNum) -> new UsageSummary.DayUsage(
                        rs.getString("day"),
                        rs.getLong("calls"),
                        rs.getLong("failures"),
                        rs.getLong("prompt_tokens"),
                        rs.getLong("completion_tokens")),
                args.toArray());

        return new UsageSummary(totalCalls, successCalls, failedCalls, promptTokens, completionTokens,
                avgLatency, p95, byDay);
    }

    public RequestLogPage requests(int page, int size, Long channelId, String status) {
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, Math.min(size, 100));
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (channelId != null) {
            where.append(" AND channel_id = ?");
            args.add(channelId);
        }
        if (status != null && !status.isBlank()) {
            String normalized = status.trim().toUpperCase(Locale.ROOT);
            if (!STATUSES.contains(normalized)) {
                throw ApiException.badRequest(Codes.INVALID_REQUEST, "status 仅支持 SUCCESS / ERROR / CLIENT_ABORTED");
            }
            where.append(" AND status = ?");
            args.add(normalized);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM llm_request_log" + where,
                Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(safeSize);
        pageArgs.add((long) (safePage - 1) * safeSize);
        List<RequestLogView> items = jdbc.query("""
                SELECT id, request_id, channel_id, subject, username, endpoint, model, stream, status,
                       http_status, error_code, prompt_tokens, completion_tokens, total_tokens,
                       latency_ms, attempt, client_ip, created_at
                FROM llm_request_log
                """ + where + " ORDER BY id DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> new RequestLogView(
                        rs.getLong("id"),
                        rs.getString("request_id"),
                        rs.getLong("channel_id"),
                        rs.getString("subject"),
                        rs.getString("username"),
                        rs.getString("endpoint"),
                        rs.getString("model"),
                        rs.getBoolean("stream"),
                        rs.getString("status"),
                        rs.getObject("http_status", Integer.class),
                        rs.getString("error_code"),
                        rs.getObject("prompt_tokens", Integer.class),
                        rs.getObject("completion_tokens", Integer.class),
                        rs.getObject("total_tokens", Integer.class),
                        rs.getInt("latency_ms"),
                        rs.getInt("attempt"),
                        rs.getString("client_ip"),
                        rs.getObject("created_at", LocalDateTime.class)),
                pageArgs.toArray());
        return new RequestLogPage(items, total == null ? 0 : total, safePage, safeSize);
    }

    private static long number(Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }
}
