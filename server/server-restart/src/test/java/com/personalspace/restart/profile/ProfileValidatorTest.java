package com.personalspace.restart.profile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.restart.error.ApiException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProfileValidatorTest {

    private final ProfileValidator validator = new ProfileValidator(new ObjectMapper());

    @Test
    void rejectsUnknownEnum() {
        ProfilePayload payload = new ProfilePayload(
                new ProfilePayload.Situation(List.of("NOT_A_CAUSE"), null, List.of(),
                        "NONE", "NONE", "NONE", "NONE", null, List.of(), null),
                ProfilePayload.Identity.empty(),
                ProfilePayload.Runway.empty(),
                ProfilePayload.Assets.empty(),
                ProfilePayload.Goals.empty(),
                ProfilePayload.Behavior.empty()
        );

        assertThatThrownBy(() -> validator.normalizeAndValidate(payload))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("situation.causes");
    }

    @Test
    void rejectsTooLongText() {
        ProfilePayload.Identity identity = new ProfilePayload.Identity(
                "STUDENT", 20, "BACHELOR", "a".repeat(121), "杭州",
                null, null, null, null, null, List.of(), null, null
        );
        ProfilePayload payload = new ProfilePayload(
                ProfilePayload.Situation.empty(),
                identity,
                ProfilePayload.Runway.empty(),
                ProfilePayload.Assets.empty(),
                ProfilePayload.Goals.empty(),
                ProfilePayload.Behavior.empty()
        );

        assertThatThrownBy(() -> validator.normalizeAndValidate(payload))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("identity.majorDomain");
    }

    @Test
    void rejectsOutOfRangeNumber() {
        ProfilePayload.Identity identity = new ProfilePayload.Identity(
                "STUDENT", 101, "BACHELOR", "计算机", "杭州",
                null, null, null, null, null, List.of(), null, null
        );
        ProfilePayload payload = new ProfilePayload(
                ProfilePayload.Situation.empty(),
                identity,
                ProfilePayload.Runway.empty(),
                ProfilePayload.Assets.empty(),
                ProfilePayload.Goals.empty(),
                ProfilePayload.Behavior.empty()
        );

        assertThatThrownBy(() -> validator.normalizeAndValidate(payload))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("identity.age");
    }

    @Test
    void rejectsTooManyContacts() {
        List<ProfilePayload.Contact> contacts = List.of(
                new ProfilePayload.Contact("A", "同学", "INFO", null),
                new ProfilePayload.Contact("B", "同学", "INFO", null),
                new ProfilePayload.Contact("C", "同学", "INFO", null),
                new ProfilePayload.Contact("D", "同学", "INFO", null),
                new ProfilePayload.Contact("E", "同学", "INFO", null),
                new ProfilePayload.Contact("F", "同学", "INFO", null)
        );
        ProfilePayload.Assets assets = new ProfilePayload.Assets(
                List.of(), List.of(), List.of(), List.of(),
                null, contacts, List.of(), null, null
        );
        ProfilePayload payload = new ProfilePayload(
                ProfilePayload.Situation.empty(),
                ProfilePayload.Identity.empty(),
                ProfilePayload.Runway.empty(),
                assets,
                ProfilePayload.Goals.empty(),
                ProfilePayload.Behavior.empty()
        );

        assertThatThrownBy(() -> validator.normalizeAndValidate(payload))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("assets.contacts");
    }

    @Test
    void normalizesWhitespaceBlankAndDuplicates() {
        ProfilePayload payload = new ProfilePayload(
                new ProfilePayload.Situation(List.of("  DEBT  ", "DEBT", ""), 6, List.of("MONEY"),
                        null, null, null, null, "STABLE", null, "   "),
                new ProfilePayload.Identity("TRANSITION", 30, "BACHELOR", "  计算机  ", " 杭州 ",
                        null, null, null, null, null, null, null, null),
                ProfilePayload.Runway.empty(),
                ProfilePayload.Assets.empty(),
                ProfilePayload.Goals.empty(),
                ProfilePayload.Behavior.empty()
        );

        ProfilePayload result = validator.normalizeAndValidate(payload);

        assertThat(result.situation().causes()).containsExactly("DEBT");
        assertThat(result.situation().impactSleep()).isEqualTo("NONE");
        assertThat(result.situation().summary()).isNull();
        assertThat(result.identity().majorDomain()).isEqualTo("计算机");
        assertThat(result.identity().city()).isEqualTo("杭州");
    }
}
