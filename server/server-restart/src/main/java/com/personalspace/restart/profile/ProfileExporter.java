package com.personalspace.restart.profile;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 把现状档案导出为可粘贴给大模型的纯文本。
 *
 * <p>未填项保持“未填写（待补充）”，不编造经历、成绩或数据；不输出 subject/username。</p>
 */
@Component
public class ProfileExporter {

    private static final String PLACEHOLDER = "未填写（待补充）";
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final NumberFormat NUMBER = NumberFormat.getIntegerInstance(Locale.CHINA);

    public String export(ProfileView view) {
        ProfilePayload p = view.profile() == null ? ProfilePayload.empty() : view.profile();
        StringBuilder sb = new StringBuilder(4096);
        sb.append("我的现状 · 人生重启方案输入\n");
        sb.append("导出时间：").append(LocalDateTime.now(ZONE).format(TS)).append('\n');
        sb.append("说明：以下内容来自本人填写；空白项保持“未填写（待补充）”，系统未做编造。\n\n");

        appendSituation(sb, p.situation());
        appendIdentity(sb, p.identity());
        appendRunway(sb, p.runway());
        appendAssets(sb, p.assets());
        appendGoals(sb, p.goals());
        appendBehavior(sb, p.behavior());
        appendDerived(sb, view.derived());
        appendMissing(sb, view.derived());

        sb.append("\n---\n");
        sb.append("本摘要由系统根据填写内容生成，未填项没有推断；系统初判仅供参考。\n");
        return sb.toString();
    }

    private void appendSituation(StringBuilder sb, ProfilePayload.Situation s) {
        sb.append("## 一、低谷性质\n");
        line(sb, "低谷原因", labels("causes", s.causes()));
        line(sb, "持续时长", months(s.durationMonths()));
        line(sb, "最痛的部分", labels("painPoints", s.painPoints()));
        line(sb, "身心影响", "睡眠 " + label("impacts", s.impactSleep())
                + " / 食欲 " + label("impacts", s.impactAppetite())
                + " / 精力 " + label("impacts", s.impactEnergy())
                + " / 情绪 " + label("impacts", s.impactMood()));
        line(sb, "下月生活费着落", label("survivalRisk", s.survivalRisk()));
        line(sb, "必须优先处理的危机", labels("crisisFlags", s.crisisFlags()));
        line(sb, "补充说明", text(s.summary()));
        sb.append('\n');
    }

    private void appendIdentity(StringBuilder sb, ProfilePayload.Identity i) {
        sb.append("## 二、身份与硬约束\n");
        line(sb, "身份阶段", label("identityStage", i.identityStage()));
        line(sb, "年龄", i.age() == null ? null : i.age() + " 岁");
        line(sb, "学历", label("educationLevel", i.educationLevel()));
        line(sb, "专业或所在领域", text(i.majorDomain()));
        line(sb, "当前城市", text(i.city()));
        line(sb, "是否接受换城市", label("relocate", i.willingRelocate()));
        line(sb, "工作年限", i.workYears() == null ? null : i.workYears() + " 年");
        line(sb, "行业与岗位", text(i.industryRole()));
        line(sb, "学校层次", text(i.schoolTier()));
        line(sb, "作息限制", text(i.scheduleLock()));
        line(sb, "必须承担的责任", labels("careResponsibilities", i.careResponsibilities()));
        line(sb, "身体状态", label("bodyState", i.bodyState()));
        line(sb, "身体限制或就医情况", text(i.healthLimits()));
        sb.append('\n');
    }

    private void appendRunway(StringBuilder sb, ProfilePayload.Runway r) {
        sb.append("## 三、跑道与现金\n");
        line(sb, "现金可支撑", months(r.cashRunwayMonths()));
        line(sb, "每月刚性支出", money(r.monthlyExpense()));
        line(sb, "工作日每天可支配时间", hours(r.freeHoursWeekday()));
        line(sb, "周末每天可支配时间", hours(r.freeHoursWeekend()));
        line(sb, "当前月收入", money(r.monthlyIncome()));
        line(sb, "每月还款", money(r.monthlyDebtPayment()));
        line(sb, "负债总额", money(r.debtTotal()));
        line(sb, "每月可自由花的钱", money(r.discretionaryBudget()));
        line(sb, "收入稳定性", label("incomeStability", r.incomeStability()));
        sb.append('\n');
    }

    private void appendAssets(StringBuilder sb, ProfilePayload.Assets a) {
        sb.append("## 四、存量资产\n");
        line(sb, "能交付结果的技能", plainList(a.skills()));
        line(sb, "证书", plainList(a.certificates()));
        line(sb, "作品、项目、实习或兼职", plainList(a.works()));
        line(sb, "做成过的事", plainList(a.pastWins()));
        line(sb, "靠什么做成", text(a.successPattern()));
        line(sb, "能真帮上忙的人", contacts(a.contacts()));
        line(sb, "有时效的资格", plainList(a.timeSensitiveAssets()));
        line(sb, "学校或公司平台资源", text(a.platformResources()));
        line(sb, "家人支持程度", label("familySupport", a.familySupport()));
        sb.append('\n');
    }

    private void appendGoals(StringBuilder sb, ProfilePayload.Goals g) {
        sb.append("## 五、目标口径\n");
        line(sb, "“超越同龄人”具体指什么", text(g.surpassDefinition()));
        line(sb, "目标期限", months(g.horizonMonths()));
        line(sb, "参照对象", text(g.referenceGroup()));
        line(sb, "参照对象的中位数水平", text(g.referenceLevel()));
        line(sb, "可量化目标", metrics(g.targetMetrics()));
        line(sb, "方向候选", labels("directions", g.directions()));
        line(sb, "方向补充说明", text(g.directionNote()));
        line(sb, "期望节奏", label("desiredPace", g.desiredPace()));
        sb.append('\n');
    }

    private void appendBehavior(StringBuilder sb, ProfilePayload.Behavior b) {
        sb.append("## 六、行为模式\n");
        line(sb, "过去半年试过什么、为什么停", text(b.pastAttempts()));
        line(sb, "反复出现的失败模式", labels("failurePatterns", b.failurePatterns()));
        line(sb, "专注力最好的时段", label("focusWindow", b.focusWindow()));
        line(sb, "靠自律还是外部监督", label("disciplineStyle", b.disciplineStyle()));
        line(sb, "更有效的驱动方式", label("motivationStyle", b.motivationStyle()));
        line(sb, "能承受多大不确定性", label("riskTolerance", b.riskTolerance()));
        line(sb, "最不能失去什么", text(b.cannotLose()));
        sb.append('\n');
    }

    private void appendDerived(StringBuilder sb, ProfileView.Derived derived) {
        sb.append("## 七、系统初判（仅供参考）\n");
        if (derived == null) {
            sb.append("- 暂未生成推导结果。\n");
            return;
        }
        line(sb, "完整度", derived.completeness().total() + "%");
        line(sb, "当前阶段", derived.stage().label());
        line(sb, "判断依据", derived.stage().reason());
        if (derived.risks().isEmpty()) {
            line(sb, "风险提示", "暂无高优先级风险。");
        } else {
            sb.append("- 风险提示：\n");
            for (ProfileView.Risk risk : derived.risks()) {
                sb.append("  - [").append(levelLabel(risk.level())).append("] ")
                        .append(risk.label()).append("：").append(risk.message()).append('\n');
            }
        }
        line(sb, "第一步建议", derived.firstStep().title() + " —— " + derived.firstStep().action());
    }

    private void appendMissing(StringBuilder sb, ProfileView.Derived derived) {
        sb.append('\n');
        sb.append("## 八、待补充必答项\n");
        if (derived == null || derived.missingRequired().isEmpty()) {
            sb.append("- 无，首层信息已具备，可直接生成方案。\n");
            return;
        }
        for (ProfileView.MissingField field : derived.missingRequired()) {
            sb.append("- ").append(field.label()).append('\n');
        }
    }

    private void line(StringBuilder sb, String label, String value) {
        sb.append("- ").append(label).append('：')
                .append(value == null || value.isBlank() ? PLACEHOLDER : value)
                .append('\n');
    }

    private String label(String key, String code) {
        if (code == null || code.isBlank()) {
            return PLACEHOLDER;
        }
        return ProfileOptions.label(key, code);
    }

    private String labels(String key, List<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return PLACEHOLDER;
        }
        List<String> labels = new ArrayList<>();
        for (String code : codes) {
            labels.add(ProfileOptions.label(key, code));
        }
        return String.join("、", labels);
    }

    private String text(String value) {
        return value == null || value.isBlank() ? PLACEHOLDER : value;
    }

    private String plainList(List<String> values) {
        if (values == null || values.isEmpty()) {
            return PLACEHOLDER;
        }
        return String.join("；", values);
    }

    private String contacts(List<ProfilePayload.Contact> values) {
        if (values == null || values.isEmpty()) {
            return PLACEHOLDER;
        }
        List<String> items = new ArrayList<>();
        for (ProfilePayload.Contact value : values) {
            String name = value.name() == null || value.name().isBlank() ? "未命名" : value.name();
            StringBuilder item = new StringBuilder(name);
            List<String> meta = new ArrayList<>();
            if (value.relation() != null && !value.relation().isBlank()) {
                meta.add(value.relation());
            }
            if (value.supportType() != null && !value.supportType().isBlank()) {
                meta.add(ProfileOptions.label("supportType", value.supportType()));
            }
            if (!meta.isEmpty()) {
                item.append("（").append(String.join(" / ", meta)).append("）");
            }
            if (value.note() != null && !value.note().isBlank()) {
                item.append("：").append(value.note());
            }
            items.add(item.toString());
        }
        return String.join("；", items);
    }

    private String metrics(List<ProfilePayload.TargetMetric> values) {
        if (values == null || values.isEmpty()) {
            return PLACEHOLDER;
        }
        List<String> items = new ArrayList<>();
        for (ProfilePayload.TargetMetric value : values) {
            String dimension = value.dimension() == null || value.dimension().isBlank()
                    ? "未指定维度" : ProfileOptions.label("metricDimension", value.dimension());
            String current = value.current() == null || value.current().isBlank()
                    ? "未填写" : value.current();
            String target = value.target() == null || value.target().isBlank()
                    ? "未填写" : value.target();
            String unit = value.unit() == null || value.unit().isBlank() ? "" : " " + value.unit();
            items.add(dimension + "：" + current + " → " + target + unit);
        }
        return String.join("；", items);
    }

    private String months(Integer value) {
        return value == null ? null : value + " 个月";
    }

    private String hours(Double value) {
        return value == null ? null : decimal(value) + " 小时";
    }

    private String money(Long value) {
        return value == null ? null : NUMBER.format(value) + " 元";
    }

    private String decimal(Double value) {
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    private String levelLabel(String level) {
        return switch (level) {
            case "HIGH" -> "高";
            case "MEDIUM" -> "中";
            case "LOW" -> "低";
            default -> "提示";
        };
    }
}
