package com.personalspace.sso.account;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import com.personalspace.sso.account.JdbcAccountService.RegistrationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JdbcAccountServiceRegistrationTest {

    private RecordingJdbcTemplate jdbcTemplate;
    private BCryptPasswordEncoder passwordEncoder;
    private JdbcAccountService accountService;

    @BeforeEach
    void setUp() {
        jdbcTemplate = new RecordingJdbcTemplate();
        passwordEncoder = new BCryptPasswordEncoder(4);
        accountService = new JdbcAccountService(jdbcTemplate, passwordEncoder);
    }

    @Test
    void registerWritesCredentialAndMembershipWithSameRandomUserId() {
        accountService.register("  new_user  ", "  新用户  ", "abc12345", "abc12345");

        assertThat(jdbcTemplate.calls).hasSize(3);
        Call userInsert = jdbcTemplate.calls.get(0);
        Call credentialInsert = jdbcTemplate.calls.get(1);
        Call membershipInsert = jdbcTemplate.calls.get(2);

        String userId = (String) userInsert.args()[0];
        assertThatCode(() -> UUID.fromString(userId)).doesNotThrowAnyException();
        assertThat(userInsert.sql()).contains("INSERT INTO app_user").contains("'self-register'");
        assertThat(userInsert.args()).containsExactly(userId, "new_user", "新用户");

        assertThat(credentialInsert.sql()).contains("INSERT INTO user_credential")
                .contains("'bcrypt'").contains("'self-register'");
        assertThat(credentialInsert.args()[0]).isEqualTo(userId);
        assertThat((String) credentialInsert.args()[1]).hasSize(64);
        String passwordHash = (String) credentialInsert.args()[2];
        assertThat(passwordEncoder.matches("abc12345", passwordHash)).isTrue();

        assertThat(membershipInsert.sql()).contains("INSERT INTO membership")
                .contains("'t_personal'").contains("'member'").contains("'self-register'");
        assertThat(membershipInsert.args()).containsExactly(userId, "new_user", "new_user");
    }

    @Test
    void registerIsTransactionalAndMembershipFailurePropagates() throws NoSuchMethodException {
        Transactional transactional = JdbcAccountService.class.getMethod("register",
                String.class, String.class, String.class, String.class)
                .getAnnotation(Transactional.class);
        assertThat(transactional).isNotNull();

        jdbcTemplate.failOn(3, new DataIntegrityViolationException("membership failed"));
        assertThatThrownBy(() -> accountService.register(
                "new_user", "新用户", "abc12345", "abc12345"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessage("membership failed");
        assertThat(jdbcTemplate.calls).hasSize(3);
    }

    @Test
    void duplicateLoginIdHasFriendlyError() {
        jdbcTemplate.failOn(1, new DuplicateKeyException("uk_app_user_login_id"));

        assertThatThrownBy(() -> accountService.register(
                "existing", "新用户", "abc12345", "abc12345"))
                .isInstanceOf(RegistrationException.class)
                .hasMessage("账号已存在");
        assertThat(jdbcTemplate.calls).hasSize(1);
    }

    @ParameterizedTest
    @MethodSource("invalidLoginIds")
    void rejectsInvalidLoginIdBeforeWriting(String loginId) {
        assertThatThrownBy(() -> accountService.register(
                loginId, "新用户", "abc12345", "abc12345"))
                .isInstanceOf(RegistrationException.class)
                .hasMessageContaining("账号须为 3–32 位");
        assertThat(jdbcTemplate.calls).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("invalidDisplayNames")
    void rejectsInvalidDisplayNameBeforeWriting(String displayName) {
        assertThatThrownBy(() -> accountService.register(
                "new_user", displayName, "abc12345", "abc12345"))
                .isInstanceOf(RegistrationException.class)
                .hasMessageContaining("显示名称须为 1–32 个字符");
        assertThat(jdbcTemplate.calls).isEmpty();
    }

    @ParameterizedTest
    @MethodSource("invalidPasswords")
    void rejectsInvalidPasswordBeforeWriting(String password) {
        assertThatThrownBy(() -> accountService.register(
                "new_user", "新用户", password, password))
                .isInstanceOf(RegistrationException.class);
        assertThat(jdbcTemplate.calls).isEmpty();
    }

    @Test
    void rejectsMismatchedPasswords() {
        assertThatThrownBy(() -> accountService.register(
                "new_user", "新用户", "abc12345", "abc12346"))
                .isInstanceOf(RegistrationException.class)
                .hasMessage("两次输入的密码不一致");
        assertThat(jdbcTemplate.calls).isEmpty();
    }

    static Stream<String> invalidLoginIds() {
        return Stream.of(null, "", "ab", "1abc", "_abc", "ab?", "a".repeat(33), "中文abc");
    }

    static Stream<String> invalidDisplayNames() {
        return Stream.of(null, "", "   ", "名".repeat(33), "bad\nname", "bad\u0001name");
    }

    static Stream<String> invalidPasswords() {
        return Stream.of(null, "", "abc123", "abcdefgh", "12345678",
                "a1".repeat(33), "界".repeat(24) + "a1");
    }

    private record Call(String sql, Object[] args) {
    }

    private static final class RecordingJdbcTemplate extends JdbcTemplate {
        private final List<Call> calls = new ArrayList<>();
        private int failOnCall;
        private RuntimeException failure;

        void failOn(int call, RuntimeException failure) {
            this.failOnCall = call;
            this.failure = failure;
        }

        @Override
        public int update(String sql, Object... args) {
            calls.add(new Call(sql, args.clone()));
            if (calls.size() == failOnCall) {
                throw failure;
            }
            return 1;
        }
    }
}
