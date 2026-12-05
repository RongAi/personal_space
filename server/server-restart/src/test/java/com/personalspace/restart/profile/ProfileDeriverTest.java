package com.personalspace.restart.profile;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileDeriverTest {

    @Test
    void emptyProfileIsUnknown() {
        ProfileView.Derived derived = ProfileDeriver.derive(ProfilePayload.empty());

        assertThat(derived.completeness().total()).isZero();
        assertThat(derived.stage().code()).isEqualTo("UNKNOWN");
        assertThat(derived.promptReady()).isFalse();
        assertThat(derived.missingRequired()).isNotEmpty();
    }

    @Test
    void cashBelowThreeMonthsLeadsToStabilize() {
        ProfilePayload payload = profile(
                new ProfilePayload.Situation(List.of("INCOME_STOP"), 4, List.of("MONEY"),
                        "NONE", "NONE", "NONE", "NONE", "STABLE", List.of(), null),
                identity("TRANSITION", "计算机"),
                new ProfilePayload.Runway(2, 5000L, 4.0, null, null, null, null, null, null),
                ProfilePayload.Goals.empty(),
                ProfilePayload.Behavior.empty()
        );

        ProfileView.Derived derived = ProfileDeriver.derive(payload);

        assertThat(derived.stage().code()).isEqualTo("STABILIZE");
        assertThat(derived.risks())
                .anyMatch(risk -> risk.code().equals("CASH") && risk.level().equals("HIGH"));
        assertThat(derived.firstStep().code()).isEqualTo("CASH");
    }

    @Test
    void severeSleepLeadsToRecover() {
        ProfilePayload payload = profile(
                new ProfilePayload.Situation(List.of("BURNOUT"), 8, List.of("EMOTION"),
                        "SEVERE", "NONE", "NONE", "NONE", "STABLE", List.of(), null),
                identity("TRANSITION", "设计"),
                new ProfilePayload.Runway(12, 5000L, 4.0, null, null, null, null, null, null),
                ProfilePayload.Goals.empty(),
                ProfilePayload.Behavior.empty()
        );

        ProfileView.Derived derived = ProfileDeriver.derive(payload);

        assertThat(derived.stage().code()).isEqualTo("RECOVER");
        assertThat(derived.risks())
                .anyMatch(risk -> risk.code().equals("HEALTH") && risk.level().equals("HIGH"));
    }

    @Test
    void firstLayerCompleteMakesPromptReady() {
        ProfileView.Derived derived = ProfileDeriver.derive(firstLayerProfile());

        assertThat(derived.promptReady()).isTrue();
    }

    @Test
    void missingMajorIsReportedAndCannotAdvance() {
        ProfilePayload payload = new ProfilePayload(
                new ProfilePayload.Situation(List.of("DEBT"), 6, List.of("MONEY"),
                        "NONE", "NONE", "NONE", "NONE", "STABLE", List.of(), null),
                new ProfilePayload.Identity("TRANSITION", 30, "BACHELOR", null, "杭州",
                        null, null, null, null, null, List.of(), null, null),
                new ProfilePayload.Runway(12, 5000L, 4.0, null, null, null, null, null, null),
                ProfilePayload.Assets.empty(),
                new ProfilePayload.Goals("月收入达到 2 万", 12, null, null,
                        List.of(), List.of("EMPLOYMENT"), null, "STEADY_YEAR"),
                new ProfilePayload.Behavior(null, List.of("FAST_START"), null, null,
                        "APPROACH", null, null)
        );

        ProfileView.Derived derived = ProfileDeriver.derive(payload);

        assertThat(derived.missingRequired())
                .anyMatch(field -> field.field().equals("majorDomain"));
        assertThat(derived.stage().code()).isNotEqualTo("ADVANCE");
        assertThat(derived.stage().provisional()).isTrue();
    }

    @Test
    void completeProfileAdvances() {
        ProfilePayload payload = new ProfilePayload(
                new ProfilePayload.Situation(List.of("STUDY_DIRECTION"), 6, List.of("NO_DIRECTION"),
                        "NONE", "NONE", "NONE", "NONE", "STABLE", List.of(), null),
                identity("TRANSITION", "计算机"),
                new ProfilePayload.Runway(12, 5000L, 4.0, 6.0, 8000L, 0L, 0L, 1000L, "STABLE"),
                new ProfilePayload.Assets(List.of("Java"), List.of(), List.of(), List.of(),
                        "持续交付", List.of(), List.of(), null, "STRONG"),
                new ProfilePayload.Goals("月收入达到 2 万", 12, "同学", "1.5 万",
                        List.of(), List.of("EMPLOYMENT"), null, "STEADY_YEAR"),
                new ProfilePayload.Behavior("试过刷题", List.of("FAST_START"), "MORNING", "MIXED",
                        "APPROACH", "MEDIUM", "健康")
        );

        ProfileView.Derived derived = ProfileDeriver.derive(payload);

        assertThat(derived.missingRequired()).isEmpty();
        assertThat(derived.stage().code()).isEqualTo("ADVANCE");
        assertThat(derived.completeness().total()).isGreaterThanOrEqualTo(70);
    }

    private static ProfilePayload firstLayerProfile() {
        return profile(
                new ProfilePayload.Situation(List.of("DEBT"), 6, List.of("MONEY"),
                        "NONE", "NONE", "NONE", "NONE", "STABLE", List.of(), null),
                identity("TRANSITION", "计算机"),
                new ProfilePayload.Runway(12, 5000L, 4.0, null, null, null, null, null, null),
                ProfilePayload.Goals.empty(),
                ProfilePayload.Behavior.empty()
        );
    }

    private static ProfilePayload.Identity identity(String stage, String major) {
        return new ProfilePayload.Identity(stage, 30, "BACHELOR", major, "杭州",
                null, null, null, null, null, List.of(), null, null);
    }

    private static ProfilePayload profile(ProfilePayload.Situation situation,
                                          ProfilePayload.Identity identity,
                                          ProfilePayload.Runway runway,
                                          ProfilePayload.Goals goals,
                                          ProfilePayload.Behavior behavior) {
        return new ProfilePayload(situation, identity, runway,
                ProfilePayload.Assets.empty(), goals, behavior);
    }
}
