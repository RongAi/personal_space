package com.personalspace.restart.profile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 「我的现状」推导器：完整度、阶段、风险、第一步建议、缺口与首层就绪状态。
 *
 * <p>纯函数，不访问数据库；同一份档案任何时候都会得到一致结果。</p>
 */
public final class ProfileDeriver {

    private ProfileDeriver() {
    }

    public static ProfileView.Derived derive(ProfilePayload payload) {
        ProfilePayload profile = payload == null ? ProfilePayload.empty() : payload;
        Map<String, Integer> sections = new LinkedHashMap<>();
        sections.put("situation", situationScore(profile.situation()));
        sections.put("identity", identityScore(profile.identity()));
        sections.put("runway", runwayScore(profile.runway()));
        sections.put("assets", assetsScore(profile.assets()));
        sections.put("goals", goalsScore(profile.goals()));
        sections.put("behavior", behaviorScore(profile.behavior()));

        int total = weightedTotal(sections);
        List<ProfileView.MissingField> missing = missingRequired(profile);
        ProfileView.Stage stage = stage(profile, total, missing);
        List<ProfileView.Risk> risks = risks(profile);
        ProfileView.FirstStep firstStep = firstStep(risks);
        boolean promptReady = promptReady(profile);

        return new ProfileView.Derived(
                new ProfileView.Completeness(total, sections),
                stage,
                risks,
                firstStep,
                missing,
                promptReady
        );
    }

    private static int weightedTotal(Map<String, Integer> sections) {
        int situation = sections.getOrDefault("situation", 0);
        int identity = sections.getOrDefault("identity", 0);
        int runway = sections.getOrDefault("runway", 0);
        int assets = sections.getOrDefault("assets", 0);
        int goals = sections.getOrDefault("goals", 0);
        int behavior = sections.getOrDefault("behavior", 0);
        int weighted = situation * 20 + identity * 20 + runway * 20
                + assets * 15 + goals * 15 + behavior * 10;
        return Math.round(weighted / 100f);
    }

    private static int situationScore(ProfilePayload.Situation s) {
        int required = filled(
                hasItems(s.causes()),
                s.durationMonths() != null,
                hasItems(s.painPoints()),
                hasText(s.survivalRisk())
        );
        int optional = filled(
                hasImpact(s.impactSleep()),
                hasImpact(s.impactAppetite()),
                hasImpact(s.impactEnergy()),
                hasImpact(s.impactMood()),
                hasItems(s.crisisFlags()),
                hasText(s.summary())
        );
        return score(required, 4, optional, 6);
    }

    private static int identityScore(ProfilePayload.Identity i) {
        int required = filled(
                hasText(i.identityStage()),
                i.age() != null,
                hasText(i.educationLevel()),
                hasText(i.majorDomain()),
                hasText(i.city())
        );
        int optional = filled(
                hasText(i.willingRelocate()),
                i.workYears() != null,
                hasText(i.industryRole()),
                hasText(i.schoolTier()),
                hasText(i.scheduleLock()),
                hasItems(i.careResponsibilities()),
                hasText(i.bodyState()),
                hasText(i.healthLimits())
        );
        return score(required, 5, optional, 8);
    }

    private static int runwayScore(ProfilePayload.Runway r) {
        int required = filled(
                r.cashRunwayMonths() != null,
                r.monthlyExpense() != null,
                r.freeHoursWeekday() != null
        );
        int optional = filled(
                r.freeHoursWeekend() != null,
                r.monthlyIncome() != null,
                r.monthlyDebtPayment() != null,
                r.debtTotal() != null,
                r.discretionaryBudget() != null,
                hasText(r.incomeStability())
        );
        return score(required, 3, optional, 6);
    }

    private static int assetsScore(ProfilePayload.Assets a) {
        int required = anyAsset(a) ? 1 : 0;
        int optional = filled(
                hasItems(a.certificates()),
                hasText(a.successPattern()),
                hasItems(a.contacts()),
                hasItems(a.timeSensitiveAssets()),
                hasText(a.platformResources()),
                hasText(a.familySupport())
        );
        return score(required, 1, optional, 6);
    }

    private static int goalsScore(ProfilePayload.Goals g) {
        int required = filled(
                hasText(g.surpassDefinition()),
                g.horizonMonths() != null
        );
        int optional = filled(
                hasText(g.referenceGroup()),
                hasText(g.referenceLevel()),
                hasItems(g.targetMetrics()),
                hasItems(g.directions()),
                hasText(g.directionNote()),
                hasText(g.desiredPace())
        );
        return score(required, 2, optional, 6);
    }

    private static int behaviorScore(ProfilePayload.Behavior b) {
        int required = filled(
                hasItems(b.failurePatterns()),
                hasText(b.motivationStyle())
        );
        int optional = filled(
                hasText(b.pastAttempts()),
                hasText(b.focusWindow()),
                hasText(b.disciplineStyle()),
                hasText(b.riskTolerance()),
                hasText(b.cannotLose())
        );
        return score(required, 2, optional, 5);
    }

    private static int filled(boolean... values) {
        int count = 0;
        for (boolean value : values) {
            if (value) {
                count++;
            }
        }
        return count;
    }

    private static int score(int requiredFilled, int requiredTotal, int optionalFilled, int optionalTotal) {
        int requiredRate = requiredTotal == 0 ? 100 : Math.round(requiredFilled * 100f / requiredTotal);
        int optionalRate = optionalTotal == 0 ? requiredRate
                : Math.round(optionalFilled * 100f / optionalTotal);
        return Math.round(requiredRate * 0.7f + optionalRate * 0.3f);
    }

    private static List<ProfileView.MissingField> missingRequired(ProfilePayload p) {
        List<ProfileView.MissingField> missing = new ArrayList<>();
        if (!hasItems(p.situation().causes())) {
            missing.add(new ProfileView.MissingField("situation", "causes", "低谷原因"));
        }
        if (p.situation().durationMonths() == null) {
            missing.add(new ProfileView.MissingField("situation", "durationMonths", "持续时长"));
        }
        if (!hasItems(p.situation().painPoints())) {
            missing.add(new ProfileView.MissingField("situation", "painPoints", "最痛的部分"));
        }
        if (!hasText(p.situation().survivalRisk())) {
            missing.add(new ProfileView.MissingField("situation", "survivalRisk", "下月生活费着落"));
        }
        if (!hasText(p.identity().identityStage())) {
            missing.add(new ProfileView.MissingField("identity", "identityStage", "身份阶段"));
        }
        if (p.identity().age() == null) {
            missing.add(new ProfileView.MissingField("identity", "age", "年龄"));
        }
        if (!hasText(p.identity().educationLevel())) {
            missing.add(new ProfileView.MissingField("identity", "educationLevel", "学历"));
        }
        if (!hasText(p.identity().majorDomain())) {
            missing.add(new ProfileView.MissingField("identity", "majorDomain", "专业或所在领域"));
        }
        if (!hasText(p.identity().city())) {
            missing.add(new ProfileView.MissingField("identity", "city", "当前城市"));
        }
        if (p.runway().cashRunwayMonths() == null) {
            missing.add(new ProfileView.MissingField("runway", "cashRunwayMonths", "现金可支撑月数"));
        }
        if (p.runway().monthlyExpense() == null) {
            missing.add(new ProfileView.MissingField("runway", "monthlyExpense", "每月刚性支出"));
        }
        if (p.runway().freeHoursWeekday() == null) {
            missing.add(new ProfileView.MissingField("runway", "freeHoursWeekday", "工作日每天可支配小时"));
        }
        if (!anyAsset(p.assets())) {
            missing.add(new ProfileView.MissingField("assets", "anyAsset", "至少一项技能、作品或做成过的事"));
        }
        if (!hasText(p.goals().surpassDefinition())) {
            missing.add(new ProfileView.MissingField("goals", "surpassDefinition", "“超越”的具体定义"));
        }
        if (p.goals().horizonMonths() == null) {
            missing.add(new ProfileView.MissingField("goals", "horizonMonths", "目标期限"));
        }
        if (!hasItems(p.behavior().failurePatterns())) {
            missing.add(new ProfileView.MissingField("behavior", "failurePatterns", "反复出现的失败模式"));
        }
        if (!hasText(p.behavior().motivationStyle())) {
            missing.add(new ProfileView.MissingField("behavior", "motivationStyle", "更有效的驱动方式"));
        }
        return missing;
    }

    private static ProfileView.Stage stage(ProfilePayload p, int completeness,
                                           List<ProfileView.MissingField> missing) {
        if (completeness == 0) {
            return new ProfileView.Stage("UNKNOWN", "待填写", "尚未填写现状档案。", true);
        }

        boolean critical = critical(p);
        boolean recover = recover(p);
        boolean explore = explore(p, completeness);
        boolean provisional = !missing.isEmpty();

        if (critical) {
            return new ProfileView.Stage("STABILIZE", "先止血",
                    criticalReason(p), provisional);
        }
        if (recover) {
            return new ProfileView.Stage("RECOVER", "先恢复",
                    "睡眠、情绪、精力或身体状态已明显受损，先恢复健康，不叠加任务。", provisional);
        }
        if (explore || provisional) {
            return new ProfileView.Stage("EXPLORE", "蓄力试错",
                    exploreReason(p, completeness), provisional);
        }
        return new ProfileView.Stage("ADVANCE", "推进",
                "现金与健康暂未触发高风险，方向与目标已具备，可以进入推进阶段。", false);
    }

    private static boolean critical(ProfilePayload p) {
        ProfilePayload.Situation s = p.situation();
        ProfilePayload.Runway r = p.runway();
        if ("CRITICAL".equals(s.survivalRisk())) {
            return true;
        }
        if (r.cashRunwayMonths() != null && r.cashRunwayMonths() < 3) {
            return true;
        }
        if (hasItem(s.crisisFlags(), "LEGAL")) {
            return true;
        }
        return r.debtTotal() != null && r.debtTotal() > 0
                && r.monthlyDebtPayment() != null && r.monthlyIncome() != null
                && r.monthlyDebtPayment() > r.monthlyIncome();
    }

    private static String criticalReason(ProfilePayload p) {
        ProfilePayload.Situation s = p.situation();
        ProfilePayload.Runway r = p.runway();
        if ("CRITICAL".equals(s.survivalRisk())) {
            return "下月房租生活费已经很危险，先止血，而不是先追求提升。";
        }
        if (r.cashRunwayMonths() != null && r.cashRunwayMonths() < 3) {
            return "现金不足 3 个月，先处理收入与刚性支出，暂不增加学习任务。";
        }
        if (hasItem(s.crisisFlags(), "LEGAL")) {
            return "存在法律纠纷，先处理时效与风险，再谈长期计划。";
        }
        return "每月还款已超过当前收入，先梳理债务与现金流，避免以贷养贷。";
    }

    private static boolean recover(ProfilePayload p) {
        ProfilePayload.Situation s = p.situation();
        ProfilePayload.Identity i = p.identity();
        return severeImpact(s) || "NEEDS_CARE".equals(i.bodyState())
                || hasItem(s.crisisFlags(), "MEDICAL") || hasItem(s.crisisFlags(), "INSOMNIA");
    }

    private static boolean explore(ProfilePayload p, int completeness) {
        ProfilePayload.Goals g = p.goals();
        if (!hasText(p.identity().majorDomain())) {
            return true;
        }
        if (!hasText(g.surpassDefinition())) {
            return true;
        }
        if (g.directions() == null || g.directions().isEmpty()
                || hasItem(g.directions(), "UNCERTAIN")) {
            return true;
        }
        return completeness < 60;
    }

    private static String exploreReason(ProfilePayload p, int completeness) {
        if (!hasText(p.identity().majorDomain())) {
            return "专业或所在领域还不清楚，方向无法定位；先补齐关键信息或做低成本试错。";
        }
        if (!hasText(p.goals().surpassDefinition())) {
            return "“超越”还没有换算成可验收的目标，先明确口径，再拆解路径。";
        }
        if (p.goals().directions() == null || p.goals().directions().isEmpty()
                || hasItem(p.goals().directions(), "UNCERTAIN")) {
            return "方向尚未确定，先用 2-4 个低成本候选做两周试错，不急着定终身目标。";
        }
        return "档案完整度 " + completeness + "%，仍有关键信息缺失；先补齐，再进入推进。";
    }

    private static List<ProfileView.Risk> risks(ProfilePayload p) {
        List<ProfileView.Risk> risks = new ArrayList<>();
        ProfilePayload.Situation s = p.situation();
        ProfilePayload.Identity i = p.identity();
        ProfilePayload.Runway r = p.runway();
        ProfilePayload.Assets a = p.assets();
        ProfilePayload.Goals g = p.goals();

        if (r.cashRunwayMonths() != null) {
            if (r.cashRunwayMonths() < 3) {
                risks.add(risk("CASH", "HIGH", "现金流",
                        "现金不足 3 个月，优先恢复稳定收入或降低刚性支出。"));
            } else if (r.cashRunwayMonths() < 6) {
                risks.add(risk("CASH", "MEDIUM", "现金流",
                        "现金可支撑不足 6 个月，建议同步准备收入备选方案。"));
            }
        }

        if (r.debtTotal() != null && r.debtTotal() > 0) {
            if (r.monthlyDebtPayment() != null && r.monthlyIncome() != null
                    && r.monthlyDebtPayment() > r.monthlyIncome()) {
                risks.add(risk("DEBT", "HIGH", "债务",
                        "每月还款已超过收入，先梳理利率、最低还款与到期日。"));
            } else if (r.monthlyExpense() != null && r.debtTotal() > r.monthlyExpense() * 6) {
                risks.add(risk("DEBT", "MEDIUM", "债务",
                        "负债已超过 6 个月刚性支出，优先制定还款顺序。"));
            } else {
                risks.add(risk("DEBT", "LOW", "债务",
                        "存在负债，建议记录余额、利率与还款日，避免遗忘。"));
            }
        }

        if (severeImpact(s) || "NEEDS_CARE".equals(i.bodyState())
                || hasItem(s.crisisFlags(), "MEDICAL") || hasItem(s.crisisFlags(), "INSOMNIA")) {
            risks.add(risk("HEALTH", "HIGH", "健康",
                    "睡眠、情绪、精力或身体状态已明显受损，优先恢复与就医。"));
        } else if (moderateImpact(s) || "CHRONIC".equals(i.bodyState())) {
            risks.add(risk("HEALTH", "MEDIUM", "健康",
                    "身心状态已有中度影响，任务量应按保底档安排。"));
        }

        if ("TIGHT".equals(s.survivalRisk())) {
            risks.add(risk("SURVIVAL", "MEDIUM", "生存风险",
                    "下月房租生活费偏紧，先确认最低现金缺口。"));
        } else if ("CRITICAL".equals(s.survivalRisk())) {
            risks.add(risk("SURVIVAL", "HIGH", "生存风险",
                    "下月基本生活费没有着落，先止血。"));
        }

        if ((g.directions() == null || g.directions().isEmpty()
                || hasItem(g.directions(), "UNCERTAIN")) || !hasText(g.surpassDefinition())) {
            risks.add(risk("DIRECTION", "MEDIUM", "方向",
                    "方向或目标口径还不清楚，先用低成本方式验证，而不是直接押注。"));
        }

        Double weekday = r.freeHoursWeekday();
        Double weekend = r.freeHoursWeekend();
        double weekly = (weekday == null ? 0 : weekday) * 5 + (weekend == null ? 0 : weekend) * 2;
        if ((weekday != null && weekday < 1)
                || ((weekend != null || weekday != null) && weekly < 7)) {
            risks.add(risk("OVERLOAD", "MEDIUM", "时间过载",
                    "每周可支配时间不足 7 小时，计划应压缩到最低保底动作。"));
        }

        boolean weakSupport = (a.contacts() == null || a.contacts().isEmpty())
                && ("OPPOSED".equals(a.familySupport()) || "UNKNOWN".equals(a.familySupport()));
        if (weakSupport) {
            risks.add(risk("SUPPORT", "MEDIUM", "支持不足",
                    "暂未列出能帮忙的人，且家庭支持不明确；先找 1-2 个可求助对象。"));
        }

        if (!anyAsset(a)) {
            risks.add(risk("ASSETS", "LOW", "存量空白",
                    "技能、作品与做成过的事都还没盘点，先从已有经历里找可复用路径。"));
        }

        if (a.timeSensitiveAssets() != null && !a.timeSensitiveAssets().isEmpty()) {
            risks.add(risk("DEADLINE", "MEDIUM", "时效资格",
                    "存在有时效的资格，确认截止日期与材料清单。"));
        }
        if (g.horizonMonths() != null && g.horizonMonths() <= 3) {
            risks.add(risk("DEADLINE", "HIGH", "时效资格",
                    "目标期限不超过 3 个月，任何时效窗口都优先处理。"));
        }

        if ((g.targetMetrics() == null || g.targetMetrics().isEmpty())
                && !hasText(g.referenceGroup())) {
            risks.add(risk("GOAL", "LOW", "目标口径",
                    "还没有量化指标或参照对象，目标容易变成模糊的努力感。"));
        }

        risks.sort(Comparator
                .comparingInt((ProfileView.Risk risk) -> levelOrder(risk.level()))
                .thenComparing(ProfileView.Risk::code));
        return risks;
    }

    private static ProfileView.FirstStep firstStep(List<ProfileView.Risk> risks) {
        if (hasRisk(risks, "CASH")) {
            return new ProfileView.FirstStep("CASH", "先处理现金流",
                    "列出下月刚性支出与可动用现金，优先恢复稳定收入；暂不增加学习任务。");
        }
        if (hasRisk(risks, "DEBT")) {
            return new ProfileView.FirstStep("DEBT", "先梳理债务",
                    "列出每笔负债的余额、利率、最低还款与到期日，先处理高息与逾期风险。");
        }
        if (hasRisk(risks, "HEALTH")) {
            return new ProfileView.FirstStep("HEALTH", "先恢复健康",
                    "优先睡眠、饮食与必要的就医；计划只保留一个最低保底动作。");
        }
        if (hasRisk(risks, "DEADLINE")) {
            return new ProfileView.FirstStep("DEADLINE", "先处理时效资格",
                    "确认截止日期、材料清单与办理入口，避免错过窗口。");
        }
        if (hasRisk(risks, "DIRECTION")) {
            return new ProfileView.FirstStep("DIRECTION", "先做低成本试错",
                    "用 2-4 个候选方向各做一次两周内可完成的小验证，不急着定终身目标。");
        }
        if (hasRisk(risks, "OVERLOAD")) {
            return new ProfileView.FirstStep("OVERLOAD", "先减载",
                    "把每日任务压缩到 1 个保底动作，先让计划能持续，再谈加速。");
        }
        if (hasRisk(risks, "SUPPORT")) {
            return new ProfileView.FirstStep("SUPPORT", "先建立支持",
                    "找 1-2 个可求助的人，明确你需要的是信息、机会、钱还是陪伴。");
        }
        if (hasRisk(risks, "ASSETS")) {
            return new ProfileView.FirstStep("ASSETS", "先盘点存量",
                    "把做成过的事、可交付技能与作品列出来，优先复用已有路径。");
        }
        return new ProfileView.FirstStep("DEFAULT", "先定 30 天目标",
                "把目标拆成一个 30 天内可验证的动作，并预约每周复盘时间。");
    }

    private static boolean promptReady(ProfilePayload p) {
        return hasItems(p.situation().causes())
                && hasItems(p.situation().painPoints())
                && p.situation().durationMonths() != null
                && hasText(p.situation().survivalRisk())
                && hasText(p.identity().identityStage())
                && hasText(p.identity().majorDomain())
                && p.runway().cashRunwayMonths() != null
                && p.runway().freeHoursWeekday() != null;
    }

    private static boolean anyAsset(ProfilePayload.Assets a) {
        return hasItems(a.skills()) || hasItems(a.works()) || hasItems(a.pastWins());
    }

    private static boolean severeImpact(ProfilePayload.Situation s) {
        return "SEVERE".equals(s.impactSleep()) || "SEVERE".equals(s.impactAppetite())
                || "SEVERE".equals(s.impactEnergy()) || "SEVERE".equals(s.impactMood());
    }

    private static boolean moderateImpact(ProfilePayload.Situation s) {
        return "MODERATE".equals(s.impactSleep()) || "MODERATE".equals(s.impactAppetite())
                || "MODERATE".equals(s.impactEnergy()) || "MODERATE".equals(s.impactMood());
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /** NONE 是默认值，不代表用户已认真回答，因此不计入完整度。 */
    private static boolean hasImpact(String value) {
        return value != null && !value.isBlank() && !"NONE".equals(value);
    }

    private static boolean hasItems(List<?> values) {
        return values != null && !values.isEmpty();
    }

    private static boolean hasItem(List<String> values, String code) {
        return values != null && values.contains(code);
    }

    private static boolean hasRisk(List<ProfileView.Risk> risks, String code) {
        for (ProfileView.Risk risk : risks) {
            if (risk.code().equals(code)) {
                return true;
            }
        }
        return false;
    }

    private static int levelOrder(String level) {
        return switch (level) {
            case "HIGH" -> 0;
            case "MEDIUM" -> 1;
            case "LOW" -> 2;
            default -> 3;
        };
    }

    private static ProfileView.Risk risk(String code, String level, String label, String message) {
        return new ProfileView.Risk(code, level, label, message);
    }
}
