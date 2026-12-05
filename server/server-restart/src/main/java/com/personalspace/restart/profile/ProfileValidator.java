package com.personalspace.restart.profile;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.restart.error.ApiException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 现状档案规范化与校验。
 *
 * <p>只校验格式与上限，不要求必答项齐全；缺口由推导器表达。</p>
 */
@Component
public class ProfileValidator {

    private static final int MAX_PAYLOAD_BYTES = 64 * 1024;

    private final ObjectMapper mapper;

    public ProfileValidator(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public ProfilePayload normalizeAndValidate(ProfilePayload input) {
        ProfilePayload result = input == null
                ? ProfilePayload.empty()
                : new ProfilePayload(
                        situation(input.situation()),
                        identity(input.identity()),
                        runway(input.runway()),
                        assets(input.assets()),
                        goals(input.goals()),
                        behavior(input.behavior())
                );
        try {
            if (mapper.writeValueAsBytes(result).length > MAX_PAYLOAD_BYTES) {
                throw ApiException.badRequest("现状档案内容过大，请精简后重试");
            }
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("现状档案序列化失败", ex);
        }
        return result;
    }

    private ProfilePayload.Situation situation(ProfilePayload.Situation value) {
        if (value == null) {
            return ProfilePayload.Situation.empty();
        }
        return new ProfilePayload.Situation(
                multi(value.causes(), "situation.causes", "causes", 6),
                integer(value.durationMonths(), "situation.durationMonths", 0, 600),
                multi(value.painPoints(), "situation.painPoints", "painPoints", 6),
                single(value.impactSleep(), "situation.impactSleep", "impacts", "NONE"),
                single(value.impactAppetite(), "situation.impactAppetite", "impacts", "NONE"),
                single(value.impactEnergy(), "situation.impactEnergy", "impacts", "NONE"),
                single(value.impactMood(), "situation.impactMood", "impacts", "NONE"),
                single(value.survivalRisk(), "situation.survivalRisk", "survivalRisk", null),
                multi(value.crisisFlags(), "situation.crisisFlags", "crisisFlags", 6),
                text(value.summary(), "situation.summary", 1000)
        );
    }

    private ProfilePayload.Identity identity(ProfilePayload.Identity value) {
        if (value == null) {
            return ProfilePayload.Identity.empty();
        }
        return new ProfilePayload.Identity(
                single(value.identityStage(), "identity.identityStage", "identityStage", null),
                integer(value.age(), "identity.age", 14, 100),
                single(value.educationLevel(), "identity.educationLevel", "educationLevel", null),
                text(value.majorDomain(), "identity.majorDomain", 120),
                text(value.city(), "identity.city", 80),
                single(value.willingRelocate(), "identity.willingRelocate", "relocate", null),
                integer(value.workYears(), "identity.workYears", 0, 60),
                text(value.industryRole(), "identity.industryRole", 120),
                text(value.schoolTier(), "identity.schoolTier", 80),
                text(value.scheduleLock(), "identity.scheduleLock", 200),
                multi(value.careResponsibilities(), "identity.careResponsibilities",
                        "careResponsibilities", 5),
                single(value.bodyState(), "identity.bodyState", "bodyState", null),
                text(value.healthLimits(), "identity.healthLimits", 300)
        );
    }

    private ProfilePayload.Runway runway(ProfilePayload.Runway value) {
        if (value == null) {
            return ProfilePayload.Runway.empty();
        }
        return new ProfilePayload.Runway(
                integer(value.cashRunwayMonths(), "runway.cashRunwayMonths", 0, 600),
                money(value.monthlyExpense(), "runway.monthlyExpense", 10_000_000L),
                decimal(value.freeHoursWeekday(), "runway.freeHoursWeekday", 0, 24),
                decimal(value.freeHoursWeekend(), "runway.freeHoursWeekend", 0, 24),
                money(value.monthlyIncome(), "runway.monthlyIncome", 10_000_000L),
                money(value.monthlyDebtPayment(), "runway.monthlyDebtPayment", 10_000_000L),
                money(value.debtTotal(), "runway.debtTotal", 1_000_000_000L),
                money(value.discretionaryBudget(), "runway.discretionaryBudget", 10_000_000L),
                single(value.incomeStability(), "runway.incomeStability", "incomeStability", null)
        );
    }

    private ProfilePayload.Assets assets(ProfilePayload.Assets value) {
        if (value == null) {
            return ProfilePayload.Assets.empty();
        }
        return new ProfilePayload.Assets(
                list(value.skills(), "assets.skills", 20, 60),
                list(value.certificates(), "assets.certificates", 20, 60),
                list(value.works(), "assets.works", 20, 120),
                list(value.pastWins(), "assets.pastWins", 10, 200),
                text(value.successPattern(), "assets.successPattern", 500),
                contacts(value.contacts(), "assets.contacts"),
                list(value.timeSensitiveAssets(), "assets.timeSensitiveAssets", 10, 100),
                text(value.platformResources(), "assets.platformResources", 300),
                single(value.familySupport(), "assets.familySupport", "familySupport", null)
        );
    }

    private ProfilePayload.Goals goals(ProfilePayload.Goals value) {
        if (value == null) {
            return ProfilePayload.Goals.empty();
        }
        return new ProfilePayload.Goals(
                text(value.surpassDefinition(), "goals.surpassDefinition", 1000),
                integer(value.horizonMonths(), "goals.horizonMonths", 1, 120),
                text(value.referenceGroup(), "goals.referenceGroup", 200),
                text(value.referenceLevel(), "goals.referenceLevel", 200),
                metrics(value.targetMetrics(), "goals.targetMetrics"),
                multi(value.directions(), "goals.directions", "directions", 6),
                text(value.directionNote(), "goals.directionNote", 500),
                single(value.desiredPace(), "goals.desiredPace", "desiredPace", null)
        );
    }

    private ProfilePayload.Behavior behavior(ProfilePayload.Behavior value) {
        if (value == null) {
            return ProfilePayload.Behavior.empty();
        }
        return new ProfilePayload.Behavior(
                text(value.pastAttempts(), "behavior.pastAttempts", 1000),
                multi(value.failurePatterns(), "behavior.failurePatterns", "failurePatterns", 8),
                single(value.focusWindow(), "behavior.focusWindow", "focusWindow", null),
                single(value.disciplineStyle(), "behavior.disciplineStyle", "disciplineStyle", null),
                single(value.motivationStyle(), "behavior.motivationStyle", "motivationStyle", null),
                single(value.riskTolerance(), "behavior.riskTolerance", "riskTolerance", null),
                text(value.cannotLose(), "behavior.cannotLose", 300)
        );
    }

    private List<ProfilePayload.Contact> contacts(List<ProfilePayload.Contact> values, String field) {
        if (values == null) {
            return List.of();
        }
        if (values.size() > 5) {
            throw ApiException.badRequest(field + " 最多 5 项");
        }
        List<ProfilePayload.Contact> result = new ArrayList<>();
        for (ProfilePayload.Contact value : values) {
            if (value == null) {
                continue;
            }
            String name = text(value.name(), field + ".name", 60);
            String relation = text(value.relation(), field + ".relation", 60);
            String type = single(value.supportType(), field + ".supportType", "supportType", null);
            String note = text(value.note(), field + ".note", 120);
            if (name == null && relation == null && type == null && note == null) {
                continue;
            }
            result.add(new ProfilePayload.Contact(name, relation, type, note));
        }
        return List.copyOf(result);
    }

    private List<ProfilePayload.TargetMetric> metrics(List<ProfilePayload.TargetMetric> values,
                                                      String field) {
        if (values == null) {
            return List.of();
        }
        if (values.size() > 8) {
            throw ApiException.badRequest(field + " 最多 8 项");
        }
        List<ProfilePayload.TargetMetric> result = new ArrayList<>();
        for (ProfilePayload.TargetMetric value : values) {
            if (value == null) {
                continue;
            }
            String dimension = single(value.dimension(), field + ".dimension", "metricDimension", null);
            String current = text(value.current(), field + ".current", 60);
            String target = text(value.target(), field + ".target", 60);
            String unit = text(value.unit(), field + ".unit", 20);
            if (dimension == null && current == null && target == null && unit == null) {
                continue;
            }
            result.add(new ProfilePayload.TargetMetric(dimension, current, target, unit));
        }
        return List.copyOf(result);
    }

    private String text(String value, String field, int maxLength) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > maxLength) {
            throw ApiException.badRequest(field + " 最长 " + maxLength + " 个字符");
        }
        return trimmed;
    }

    private List<String> list(List<String> values, String field, int maxItems, int itemMaxLength) {
        if (values == null) {
            return List.of();
        }
        if (values.size() > maxItems) {
            throw ApiException.badRequest(field + " 最多 " + maxItems + " 项");
        }
        Set<String> result = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null) {
                continue;
            }
            String trimmed = value.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            if (trimmed.length() > itemMaxLength) {
                throw ApiException.badRequest(field + " 单项最长 " + itemMaxLength + " 个字符");
            }
            result.add(trimmed);
        }
        if (result.size() > maxItems) {
            throw ApiException.badRequest(field + " 最多 " + maxItems + " 项");
        }
        return List.copyOf(result);
    }

    private List<String> multi(List<String> values, String field, String optionsKey, int maxItems) {
        List<String> normalized = list(values, field, maxItems, 60);
        Set<String> allowed = ProfileOptions.allowed(optionsKey);
        for (String value : normalized) {
            if (!allowed.contains(value)) {
                throw ApiException.badRequest(field + " 包含不支持的选项");
            }
        }
        return normalized;
    }

    private String single(String value, String field, String optionsKey, String defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        String trimmed = value.trim();
        if (!ProfileOptions.allowed(optionsKey).contains(trimmed)) {
            throw ApiException.badRequest(field + " 不是支持的选项");
        }
        return trimmed;
    }

    private Integer integer(Integer value, String field, int min, int max) {
        if (value == null) {
            return null;
        }
        if (value < min || value > max) {
            throw ApiException.badRequest(field + " 必须在 " + min + " 到 " + max + " 之间");
        }
        return value;
    }

    private Double decimal(Double value, String field, double min, double max) {
        if (value == null) {
            return null;
        }
        if (value < min || value > max) {
            throw ApiException.badRequest(field + " 必须在 " + min + " 到 " + max + " 之间");
        }
        return value;
    }

    private Long money(Long value, String field, long max) {
        if (value == null) {
            return null;
        }
        if (value < 0 || value > max) {
            throw ApiException.badRequest(field + " 必须在 0 到 " + max + " 之间");
        }
        return value;
    }
}
