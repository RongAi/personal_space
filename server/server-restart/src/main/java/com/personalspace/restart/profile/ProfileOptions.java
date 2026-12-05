package com.personalspace.restart.profile;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 「我的现状」字段与枚举字典。
 *
 * <p>后端校验、导出文案、前端 options 接口共用这一份口径，避免中文标签散落。</p>
 */
public final class ProfileOptions {

    private ProfileOptions() {
    }

    public record Option(String code, String label) {
    }

    public record Field(
            String key,
            String label,
            String type,
            boolean required,
            Integer min,
            Integer max,
            Integer maxLength,
            Integer maxItems,
            String optionsKey
    ) {
    }

    public record Section(String key, String label, int weight, List<Field> fields) {
    }

    public record Response(
            List<Section> sections,
            Map<String, List<Option>> enums,
            List<Option> stages,
            List<Option> riskLevels
    ) {
    }

    private static final Map<String, List<Option>> ENUMS = buildEnums();
    private static final Map<String, Set<String>> ALLOWED = buildAllowed();
    private static final List<Option> STAGES = List.of(
            new Option("UNKNOWN", "待填写"),
            new Option("STABILIZE", "先止血"),
            new Option("RECOVER", "先恢复"),
            new Option("EXPLORE", "蓄力试错"),
            new Option("ADVANCE", "推进")
    );
    private static final List<Option> RISK_LEVELS = List.of(
            new Option("HIGH", "高"),
            new Option("MEDIUM", "中"),
            new Option("LOW", "低"),
            new Option("INFO", "提示")
    );
    private static final List<Section> SECTIONS = buildSections();

    public static Response response() {
        return new Response(SECTIONS, ENUMS, STAGES, RISK_LEVELS);
    }

    public static List<Option> options(String key) {
        return ENUMS.getOrDefault(key, List.of());
    }

    public static Set<String> allowed(String key) {
        return ALLOWED.getOrDefault(key, Set.of());
    }

    /** 返回枚举中文标签；未知 code 原样返回，null 返回 null。 */
    public static String label(String key, String code) {
        if (code == null) {
            return null;
        }
        for (Option option : options(key)) {
            if (option.code().equals(code)) {
                return option.label();
            }
        }
        return code;
    }

    private static Map<String, Set<String>> buildAllowed() {
        Map<String, Set<String>> result = new LinkedHashMap<>();
        ENUMS.forEach((key, options) -> {
            Set<String> codes = new LinkedHashSet<>();
            options.forEach(option -> codes.add(option.code()));
            result.put(key, Collections.unmodifiableSet(codes));
        });
        return Collections.unmodifiableMap(result);
    }

    private static Map<String, List<Option>> buildEnums() {
        Map<String, List<Option>> map = new LinkedHashMap<>();
        map.put("causes", List.of(
                new Option("JOB_LOSS", "失业"),
                new Option("INCOME_STOP", "收入中断"),
                new Option("DEBT", "负债"),
                new Option("HEALTH", "健康"),
                new Option("RELATIONSHIP", "感情或家庭关系"),
                new Option("STUDY_DIRECTION", "学业或方向迷茫"),
                new Option("BURNOUT", "长期消耗或倦怠"),
                new Option("COMPOSITE", "多件事叠加"),
                new Option("OTHER", "其他")
        ));
        map.put("painPoints", List.of(
                new Option("MONEY", "钱"),
                new Option("ACADEMIC_WORK", "学业或业绩"),
                new Option("BODY_ENERGY", "身体精力"),
                new Option("EMOTION", "情绪动力"),
                new Option("FAMILY", "家庭关系"),
                new Option("NO_DIRECTION", "没方向")
        ));
        map.put("impacts", List.of(
                new Option("NONE", "没有明显影响"),
                new Option("MILD", "轻度"),
                new Option("MODERATE", "中度"),
                new Option("SEVERE", "严重")
        ));
        map.put("survivalRisk", List.of(
                new Option("STABLE", "基本稳定"),
                new Option("TIGHT", "偏紧"),
                new Option("CRITICAL", "已经很危险")
        ));
        map.put("crisisFlags", List.of(
                new Option("DEBT_PRESSURE", "负债压力"),
                new Option("CAREGIVER", "养家或照护"),
                new Option("MEDICAL", "需要就医"),
                new Option("INSOMNIA", "长期失眠"),
                new Option("LEGAL", "法律纠纷"),
                new Option("OTHER", "其他")
        ));
        map.put("identityStage", List.of(
                new Option("STUDENT", "在读"),
                new Option("EMPLOYED", "已工作"),
                new Option("TRANSITION", "待业或过渡期"),
                new Option("FREELANCE", "自由职业"),
                new Option("OTHER", "其他")
        ));
        map.put("educationLevel", List.of(
                new Option("HIGH_SCHOOL_OR_BELOW", "高中及以下"),
                new Option("COLLEGE", "大专"),
                new Option("BACHELOR", "本科"),
                new Option("MASTER", "硕士"),
                new Option("DOCTOR", "博士")
        ));
        map.put("relocate", List.of(
                new Option("YES", "可以"),
                new Option("NO", "不可以"),
                new Option("CONDITIONAL", "看条件")
        ));
        map.put("careResponsibilities", List.of(
                new Option("ELDER_CARE", "赡养"),
                new Option("CHILD_CARE", "抚养"),
                new Option("MORTGAGE", "房贷"),
                new Option("FAMILY_BUSINESS", "家庭事务"),
                new Option("OTHER", "其他")
        ));
        map.put("bodyState", List.of(
                new Option("GOOD", "状态良好"),
                new Option("FATIGUED", "容易疲惫"),
                new Option("CHRONIC", "有慢性问题"),
                new Option("NEEDS_CARE", "需要就医或照护")
        ));
        map.put("incomeStability", List.of(
                new Option("STABLE", "稳定"),
                new Option("VOLATILE", "波动"),
                new Option("NONE", "目前没有收入"),
                new Option("UNKNOWN", "说不清")
        ));
        map.put("supportType", List.of(
                new Option("INFO", "信息"),
                new Option("OPPORTUNITY", "机会"),
                new Option("MONEY", "钱"),
                new Option("EMOTIONAL", "情绪支持"),
                new Option("OTHER", "其他")
        ));
        map.put("familySupport", List.of(
                new Option("STRONG", "支持"),
                new Option("NEUTRAL", "中立"),
                new Option("OPPOSED", "反对"),
                new Option("UNKNOWN", "不清楚")
        ));
        map.put("directions", List.of(
                new Option("POSTGRAD", "考研"),
                new Option("CIVIL_SERVICE", "考公"),
                new Option("EMPLOYMENT", "进公司"),
                new Option("CONTENT", "做内容"),
                new Option("CAREER_CHANGE", "转行"),
                new Option("ENTREPRENEURSHIP", "自己干"),
                new Option("UNCERTAIN", "还不确定"),
                new Option("OTHER", "其他")
        ));
        map.put("metricDimension", List.of(
                new Option("INCOME", "收入"),
                new Option("POSITION", "职位层级"),
                new Option("WORK", "作品或影响力"),
                new Option("ASSET", "资产"),
                new Option("BODY", "身体状态"),
                new Option("OTHER", "其他")
        ));
        map.put("desiredPace", List.of(
                new Option("QUICK_RESULT", "3 个月看到第一个结果"),
                new Option("STEADY_YEAR", "用 1 年做扎实"),
                new Option("LONG_TERM", "按 3-5 年长期推进")
        ));
        map.put("failurePatterns", List.of(
                new Option("FAST_START", "开头太猛"),
                new Option("THREE_DAY_HEAT", "三天热度"),
                new Option("COMPARISON_COLLAPSE", "跟人一比就泄气"),
                new Option("PERFECTIONISM", "完美主义不敢开始"),
                new Option("NO_SUPERVISION", "没人监督就废"),
                new Option("EMOTIONAL_CYCLE", "情绪周期性崩塌"),
                new Option("FREQUENT_SWITCH", "频繁换赛道"),
                new Option("INTERPERSONAL", "人际冲突"),
                new Option("OTHER", "其他")
        ));
        map.put("focusWindow", List.of(
                new Option("MORNING", "早晨"),
                new Option("AFTERNOON", "下午"),
                new Option("EVENING", "傍晚"),
                new Option("NIGHT", "深夜"),
                new Option("UNSTABLE", "不固定")
        ));
        map.put("disciplineStyle", List.of(
                new Option("SELF", "主要靠自律"),
                new Option("EXTERNAL", "主要靠外部监督"),
                new Option("MIXED", "两者都有")
        ));
        map.put("motivationStyle", List.of(
                new Option("APPROACH", "被目标吸引"),
                new Option("AVOIDANCE", "被危机感推动"),
                new Option("MIXED", "两者都有")
        ));
        map.put("riskTolerance", List.of(
                new Option("LOW", "低"),
                new Option("MEDIUM", "中"),
                new Option("HIGH", "高")
        ));
        return Collections.unmodifiableMap(map);
    }

    private static List<Section> buildSections() {
        return List.of(
                new Section("situation", "低谷性质", 20, List.of(
                        multi("causes", "低谷原因", true, 6, "causes"),
                        number("durationMonths", "持续时长（月）", true, 0, 600),
                        multi("painPoints", "最痛的部分", true, 6, "painPoints"),
                        single("impactSleep", "睡眠影响", false, "impacts"),
                        single("impactAppetite", "食欲影响", false, "impacts"),
                        single("impactEnergy", "精力影响", false, "impacts"),
                        single("impactMood", "情绪影响", false, "impacts"),
                        single("survivalRisk", "下月生活费着落", true, "survivalRisk"),
                        multi("crisisFlags", "必须优先处理的危机", false, 6, "crisisFlags"),
                        text("summary", "补充说明", false, 1000)
                )),
                new Section("identity", "身份与硬约束", 20, List.of(
                        single("identityStage", "身份阶段", true, "identityStage"),
                        number("age", "年龄", true, 14, 100),
                        single("educationLevel", "学历", true, "educationLevel"),
                        text("majorDomain", "专业或所在领域", true, 120),
                        text("city", "当前城市", true, 80),
                        single("willingRelocate", "是否接受换城市", false, "relocate"),
                        number("workYears", "工作年限", false, 0, 60),
                        text("industryRole", "行业与岗位", false, 120),
                        text("schoolTier", "学校层次", false, 80),
                        text("scheduleLock", "作息被什么绑死", false, 200),
                        multi("careResponsibilities", "必须承担的责任", false, 5, "careResponsibilities"),
                        single("bodyState", "身体状态", false, "bodyState"),
                        text("healthLimits", "身体限制或就医情况", false, 300)
                )),
                new Section("runway", "跑道与现金", 20, List.of(
                        number("cashRunwayMonths", "现金可支撑月数", true, 0, 600),
                        number("monthlyExpense", "每月刚性支出（元）", true, 0, 10_000_000),
                        number("freeHoursWeekday", "工作日每天可支配小时", true, 0, 24),
                        number("freeHoursWeekend", "周末每天可支配小时", false, 0, 24),
                        number("monthlyIncome", "当前月收入（元）", false, 0, 10_000_000),
                        number("monthlyDebtPayment", "每月还款（元）", false, 0, 10_000_000),
                        number("debtTotal", "负债总额（元）", false, 0, 1_000_000_000),
                        number("discretionaryBudget", "每月可自由花的钱（元）", false, 0, 10_000_000),
                        single("incomeStability", "收入稳定性", false, "incomeStability")
                )),
                new Section("assets", "存量资产", 15, List.of(
                        itemList("skills", "能交付结果的技能", 20, 60),
                        itemList("certificates", "证书", 20, 60),
                        itemList("works", "作品、项目、实习或兼职", 20, 120),
                        itemList("pastWins", "做成过的事", 10, 200),
                        text("successPattern", "靠什么做成", false, 500),
                        new Field("contacts", "能真帮上忙的人", "contact", false, null, null, null, 5, null),
                        itemList("timeSensitiveAssets", "有时效的资格", 10, 100),
                        text("platformResources", "学校或公司平台资源", false, 300),
                        single("familySupport", "家人支持程度", false, "familySupport")
                )),
                new Section("goals", "目标口径", 15, List.of(
                        text("surpassDefinition", "“超越同龄人”具体指什么", true, 1000),
                        number("horizonMonths", "目标期限（月）", true, 1, 120),
                        text("referenceGroup", "参照对象", false, 200),
                        text("referenceLevel", "参照对象的中位数水平", false, 200),
                        new Field("targetMetrics", "可量化目标", "metric", false, null, null, null, 8, null),
                        multi("directions", "方向候选", false, 6, "directions"),
                        text("directionNote", "方向补充说明", false, 500),
                        single("desiredPace", "期望节奏", false, "desiredPace")
                )),
                new Section("behavior", "行为模式", 10, List.of(
                        text("pastAttempts", "过去半年试过什么、为什么停", false, 1000),
                        multi("failurePatterns", "反复出现的失败模式", true, 8, "failurePatterns"),
                        single("focusWindow", "专注力最好的时段", false, "focusWindow"),
                        single("disciplineStyle", "靠自律还是外部监督", false, "disciplineStyle"),
                        single("motivationStyle", "更有效的驱动方式", true, "motivationStyle"),
                        single("riskTolerance", "能承受多大不确定性", false, "riskTolerance"),
                        text("cannotLose", "最不能失去什么", false, 300)
                ))
        );
    }

    private static Field text(String key, String label, boolean required, int maxLength) {
        return new Field(key, label, "text", required, null, null, maxLength, null, null);
    }

    private static Field number(String key, String label, boolean required, int min, int max) {
        return new Field(key, label, "number", required, min, max, null, null, null);
    }

    private static Field single(String key, String label, boolean required, String optionsKey) {
        return new Field(key, label, "enum", required, null, null, null, null, optionsKey);
    }

    private static Field multi(String key, String label, boolean required, int maxItems, String optionsKey) {
        return new Field(key, label, "multi", required, null, null, null, maxItems, optionsKey);
    }

    private static Field itemList(String key, String label, int maxItems, int maxLength) {
        return new Field(key, label, "list", false, null, null, maxLength, maxItems, null);
    }
}
