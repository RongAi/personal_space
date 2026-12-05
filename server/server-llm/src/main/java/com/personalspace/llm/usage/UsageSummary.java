package com.personalspace.llm.usage;

import java.util.List;

/**
 * 用量聚合结果。
 */
public record UsageSummary(
        long totalCalls,
        long successCalls,
        long failedCalls,
        long promptTokens,
        long completionTokens,
        long avgLatencyMs,
        long p95LatencyMs,
        List<DayUsage> byDay) {

    public record DayUsage(
            String date,
            long calls,
            long failures,
            long promptTokens,
            long completionTokens) {
    }
}
