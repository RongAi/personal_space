package com.personalspace.restart.profile;

import java.util.List;

/**
 * 「我的现状」六组档案。
 *
 * <p>字段均为可空：档案允许分次填写，是否齐全由 {@link ProfileDeriver} 计算，
 * 不在保存时强制补全。</p>
 */
public record ProfilePayload(
        Situation situation,
        Identity identity,
        Runway runway,
        Assets assets,
        Goals goals,
        Behavior behavior
) {

    public static ProfilePayload empty() {
        return new ProfilePayload(
                Situation.empty(),
                Identity.empty(),
                Runway.empty(),
                Assets.empty(),
                Goals.empty(),
                Behavior.empty()
        );
    }

    /** 低谷性质。 */
    public record Situation(
            List<String> causes,
            Integer durationMonths,
            List<String> painPoints,
            String impactSleep,
            String impactAppetite,
            String impactEnergy,
            String impactMood,
            String survivalRisk,
            List<String> crisisFlags,
            String summary
    ) {
        public static Situation empty() {
            return new Situation(
                    List.of(), null, List.of(),
                    "NONE", "NONE", "NONE", "NONE",
                    null, List.of(), null
            );
        }
    }

    /** 身份与硬约束。 */
    public record Identity(
            String identityStage,
            Integer age,
            String educationLevel,
            String majorDomain,
            String city,
            String willingRelocate,
            Integer workYears,
            String industryRole,
            String schoolTier,
            String scheduleLock,
            List<String> careResponsibilities,
            String bodyState,
            String healthLimits
    ) {
        public static Identity empty() {
            return new Identity(
                    null, null, null, null, null,
                    null, null, null, null, null,
                    List.of(), null, null
            );
        }
    }

    /** 跑道与现金。 */
    public record Runway(
            Integer cashRunwayMonths,
            Long monthlyExpense,
            Double freeHoursWeekday,
            Double freeHoursWeekend,
            Long monthlyIncome,
            Long monthlyDebtPayment,
            Long debtTotal,
            Long discretionaryBudget,
            String incomeStability
    ) {
        public static Runway empty() {
            return new Runway(
                    null, null, null, null,
                    null, null, null, null, null
            );
        }
    }

    /** 存量资产。 */
    public record Assets(
            List<String> skills,
            List<String> certificates,
            List<String> works,
            List<String> pastWins,
            String successPattern,
            List<Contact> contacts,
            List<String> timeSensitiveAssets,
            String platformResources,
            String familySupport
    ) {
        public static Assets empty() {
            return new Assets(
                    List.of(), List.of(), List.of(), List.of(),
                    null, List.of(), List.of(), null, null
            );
        }
    }

    /** 能真帮上忙的人。 */
    public record Contact(
            String name,
            String relation,
            String supportType,
            String note
    ) {
    }

    /** 目标口径。 */
    public record Goals(
            String surpassDefinition,
            Integer horizonMonths,
            String referenceGroup,
            String referenceLevel,
            List<TargetMetric> targetMetrics,
            List<String> directions,
            String directionNote,
            String desiredPace
    ) {
        public static Goals empty() {
            return new Goals(
                    null, null, null, null,
                    List.of(), List.of(), null, null
            );
        }
    }

    /** 可量化目标。 */
    public record TargetMetric(
            String dimension,
            String current,
            String target,
            String unit
    ) {
    }

    /** 行为模式。 */
    public record Behavior(
            String pastAttempts,
            List<String> failurePatterns,
            String focusWindow,
            String disciplineStyle,
            String motivationStyle,
            String riskTolerance,
            String cannotLose
    ) {
        public static Behavior empty() {
            return new Behavior(
                    null, List.of(), null, null, null, null, null
            );
        }
    }
}
