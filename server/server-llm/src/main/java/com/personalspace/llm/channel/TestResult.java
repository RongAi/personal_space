package com.personalspace.llm.channel;

/**
 * 连通性测试结果（测试动作本身成功返回 200，由 ok 表示上游是否可用）。
 */
public record TestResult(boolean ok, int latencyMs, Integer upstreamStatus, String code, String message) {
}
