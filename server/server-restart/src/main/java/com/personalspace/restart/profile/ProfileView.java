package com.personalspace.restart.profile;

import java.util.List;
import java.util.Map;

/**
 * 「我的现状」响应：原始档案 + 服务端实时推导结果。
 */
public record ProfileView(
        String subject,
        long version,
        String updatedAt,
        ProfilePayload profile,
        Derived derived
) {

    public record Derived(
            Completeness completeness,
            Stage stage,
            List<Risk> risks,
            FirstStep firstStep,
            List<MissingField> missingRequired,
            boolean promptReady
    ) {
    }

    /**
     * 完整度：总分 0-100，sections 为六组分数。
     */
    public record Completeness(int total, Map<String, Integer> sections) {
    }

    /**
     * 所处阶段。provisional=true 表示仍有必答项未填，阶段最高只到蓄力试错。
     */
    public record Stage(String code, String label, String reason, boolean provisional) {
    }

    /**
     * 风险提示。level 为 HIGH / MEDIUM / LOW / INFO。
     */
    public record Risk(String code, String level, String label, String message) {
    }

    /**
     * 第一步建议。
     */
    public record FirstStep(String code, String title, String action) {
    }

    /**
     * 缺失的必答项。
     */
    public record MissingField(String group, String field, String label) {
    }
}
