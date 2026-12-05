package com.personalspace.restart.profile;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileExporterTest {

    private final ProfileExporter exporter = new ProfileExporter();

    @Test
    void emptyProfileUsesPlaceholderAndNoSubject() {
        ProfilePayload payload = ProfilePayload.empty();

        String text = exporter.export(view("sub-secret", payload));

        assertThat(text).contains("未填写（待补充）");
        assertThat(text).contains("待填写");
        assertThat(text).contains("系统初判");
        assertThat(text).doesNotContain("sub-secret");
    }

    @Test
    void zeroIsAValidValueAndNotReplaced() {
        ProfilePayload payload = new ProfilePayload(
                ProfilePayload.Situation.empty(),
                ProfilePayload.Identity.empty(),
                new ProfilePayload.Runway(0, 0L, 0.0, null, null, null, null, null, null),
                ProfilePayload.Assets.empty(),
                ProfilePayload.Goals.empty(),
                ProfilePayload.Behavior.empty()
        );

        String text = exporter.export(view("sub-1", payload));

        assertThat(text).contains("现金可支撑：0 个月");
        assertThat(text).contains("每月刚性支出：0 元");
        assertThat(text).contains("工作日每天可支配时间：0 小时");
    }

    @Test
    void filledProfileContainsLabelsStageAndRisks() {
        ProfilePayload payload = new ProfilePayload(
                new ProfilePayload.Situation(List.of("INCOME_STOP"), 4, List.of("MONEY"),
                        "NONE", "NONE", "NONE", "NONE", "STABLE", List.of(), null),
                new ProfilePayload.Identity("TRANSITION", 30, "BACHELOR", "计算机", "杭州",
                        null, null, null, null, null, List.of(), null, null),
                new ProfilePayload.Runway(2, 5000L, 4.0, null, null, null, null, null, null),
                ProfilePayload.Assets.empty(),
                ProfilePayload.Goals.empty(),
                ProfilePayload.Behavior.empty()
        );

        String text = exporter.export(view("sub-2", payload));

        assertThat(text).contains("## 一、低谷性质");
        assertThat(text).contains("收入中断");
        assertThat(text).contains("先止血");
        assertThat(text).contains("[高]");
        assertThat(text).contains("先处理现金流");
    }

    private ProfileView view(String subject, ProfilePayload payload) {
        return new ProfileView(subject, 1, "2026-11-25 10:00:00", payload,
                ProfileDeriver.derive(payload));
    }
}
