package com.personalspace.sso.account;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ManagedAccountServiceTest {

    private JdbcTemplate jdbc;
    private BCryptPasswordEncoder passwordEncoder;
    private ManagedAccountService accounts;
    private AtomicReference<AccountRow> currentRow;
    private List<SqlUpdate> updates;
    private int actorAdminCount;
    private int otherAdminCount;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        passwordEncoder = new BCryptPasswordEncoder(4);
        accounts = new ManagedAccountService(jdbc, passwordEncoder);
        currentRow = new AtomicReference<>(new AccountRow(
                9, "user-9", "target", "target", "目标用户",
                "active", "member", "active", LocalDateTime.now()));
        updates = new ArrayList<>();
        actorAdminCount = 1;
        otherAdminCount = 1;

        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(Object[].class)))
                .thenAnswer(invocation -> invocation.getArgument(0, String.class).contains("m.sub = ?")
                        ? actorAdminCount : otherAdminCount);
        when(jdbc.queryForObject(anyString(), eq(String.class), any(Object[].class)))
                .thenReturn("t_personal");
        doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            RowMapper<Object> mapper = (RowMapper<Object>) invocation.getArgument(1);
            return List.of(mapper.mapRow(resultSet(currentRow.get()), 0));
        }).when(jdbc).query(anyString(), any(RowMapper.class), any(Object[].class));
        doAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            Object[] args = Arrays.copyOfRange(
                    invocation.getArguments(), 1, invocation.getArguments().length);
            updates.add(new SqlUpdate(sql, args.clone()));
            applyUpdate(sql, args);
            return 1;
        }).when(jdbc).update(anyString(), any(Object[].class));
    }

    @Test
    void createWritesAccountCredentialAndMembershipWithDefaultPasswordHash() {
        ManagedAccountService.CreatedUser created = accounts.create(
                "admin", "  new_user  ", "  新用户  ", "member");

        assertThat(created.password()).isEqualTo("Abc23#$");
        assertThat(created.user().loginId()).isEqualTo("new_user");
        assertThat(created.user().displayName()).isEqualTo("新用户");
        assertThat(updates).hasSize(3);
        String userId = (String) updates.get(0).args()[0];
        assertThat(updates.get(1).args()[0]).isEqualTo(userId);
        assertThat(updates.get(2).args()[1]).isEqualTo(userId);
        assertThat(passwordEncoder.matches("Abc23#$", (String) updates.get(1).args()[2])).isTrue();
        assertThat(updates.get(1).sql()).contains("'bcrypt'").contains("CURRENT_TIMESTAMP(3)");
    }

    @Test
    void duplicateLoginIdBecomesConflict() {
        doAnswer(invocation -> {
            throw new DuplicateKeyException("uk_app_user_login_id");
        }).when(jdbc).update(anyString(), any(Object[].class));

        assertThatThrownBy(() -> accounts.create("admin", "existing", "用户", "member"))
                .isInstanceOfSatisfying(ManagedAccountException.class, ex -> {
                    assertThat(ex.code()).isEqualTo("LOGIN_ID_EXISTS");
                    assertThat(ex.status().value()).isEqualTo(409);
                });
    }

    @Test
    void rejectsNonAdministratorBeforeWriting() {
        actorAdminCount = 0;

        assertThatThrownBy(() -> accounts.create("member", "new_user", "用户", "member"))
                .isInstanceOfSatisfying(ManagedAccountException.class,
                        ex -> assertThat(ex.status().value()).isEqualTo(403));
        assertThat(updates).isEmpty();
    }

    @Test
    void rejectsSelfDelete() {
        AccountRow row = currentRow.get();
        currentRow.set(new AccountRow(row.id(), row.userId(), "admin", "admin", "管理员",
                "active", "tenant_admin", "active", row.joinedAt()));

        assertThatThrownBy(() -> accounts.delete("admin", row.id()))
                .isInstanceOfSatisfying(ManagedAccountException.class,
                        ex -> assertThat(ex.code()).isEqualTo("SELF_DELETE_FORBIDDEN"));
        assertThat(updates).isEmpty();
    }

    @Test
    void rejectsRemovingLastAdministrator() {
        AccountRow row = currentRow.get();
        currentRow.set(new AccountRow(row.id(), row.userId(), "other_admin", "other_admin", "管理员",
                "active", "tenant_admin", "active", row.joinedAt()));
        otherAdminCount = 0;

        assertThatThrownBy(() -> accounts.delete("admin", row.id()))
                .isInstanceOfSatisfying(ManagedAccountException.class,
                        ex -> assertThat(ex.code()).isEqualTo("LAST_ADMIN_REQUIRED"));
        assertThat(updates).isEmpty();
    }

    @Test
    void deleteSoftDeletesMembershipAccountAndCredential() {
        accounts.delete("admin", 9);

        assertThat(updates).hasSize(3);
        assertThat(updates.get(0).sql()).contains("status = 'removed'")
                .contains("deleted_token = id").contains("deleted_at");
        assertThat(updates.get(1).sql()).contains("UPDATE app_user")
                .contains("status = 'disabled'").contains("deleted_at");
        assertThat(updates.get(2).sql()).contains("UPDATE user_credential")
                .contains("status = 'disabled'");
    }

    @Test
    void updateCannotDemoteLastAdministrator() {
        AccountRow row = currentRow.get();
        currentRow.set(new AccountRow(row.id(), row.userId(), "other_admin", "other_admin", "管理员",
                "active", "tenant_admin", "active", row.joinedAt()));
        otherAdminCount = 0;

        assertThatThrownBy(() -> accounts.update("admin", 9, "管理员", "member", "active"))
                .isInstanceOfSatisfying(ManagedAccountException.class,
                        ex -> assertThat(ex.code()).isEqualTo("LAST_ADMIN_REQUIRED"));
        assertThat(updates).isEmpty();
    }

    @Test
    void updateChangesOnlyDisplayNameRoleAndStatus() {
        ManagedAccountService.ManagedUser updated = accounts.update(
                "admin", 9, "新名称", "tenant_admin", "disabled");

        assertThat(updated.displayName()).isEqualTo("新名称");
        assertThat(updated.roleCode()).isEqualTo("tenant_admin");
        assertThat(updated.status()).isEqualTo("disabled");
        assertThat(updates).hasSize(2);
        assertThat(updates.get(0).sql()).doesNotContain("login_id");
        assertThat(updates.get(1).sql()).doesNotContain("username").doesNotContain("sub =");
    }

    @Test
    void resetPasswordStoresNewBcryptHash() {
        String password = accounts.resetPassword("admin", 9);

        assertThat(password).isEqualTo("Abc23#$");
        assertThat(updates).hasSize(1);
        assertThat(updates.get(0).sql()).contains("pwd_changed_at = CURRENT_TIMESTAMP(3)");
        assertThat(passwordEncoder.matches("Abc23#$", (String) updates.get(0).args()[0])).isTrue();
    }

    private void applyUpdate(String sql, Object[] args) {
        AccountRow row = currentRow.get();
        if (sql.startsWith("INSERT INTO app_user")) {
            currentRow.set(new AccountRow(row.id(), (String) args[0], (String) args[1], (String) args[1],
                    (String) args[2], "active", row.roleCode(), "active", row.joinedAt()));
        } else if (sql.startsWith("UPDATE app_user SET display_name_masked")) {
            currentRow.set(new AccountRow(row.id(), row.userId(), row.subject(), row.loginId(),
                    (String) args[0], (String) args[1], row.roleCode(), row.membershipStatus(), row.joinedAt()));
        } else if (sql.startsWith("UPDATE membership SET role_code")) {
            currentRow.set(new AccountRow(row.id(), row.userId(), row.subject(), row.loginId(),
                    row.displayName(), row.userStatus(), (String) args[0], row.membershipStatus(), row.joinedAt()));
        }
    }

    private static ResultSet resultSet(AccountRow row) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getLong("id")).thenReturn(row.id());
        when(rs.getString("user_id")).thenReturn(row.userId());
        when(rs.getString("sub")).thenReturn(row.subject());
        when(rs.getString("login_id")).thenReturn(row.loginId());
        when(rs.getString("display_name_masked")).thenReturn(row.displayName());
        when(rs.getString("user_status")).thenReturn(row.userStatus());
        when(rs.getString("role_code")).thenReturn(row.roleCode());
        when(rs.getString("membership_status")).thenReturn(row.membershipStatus());
        when(rs.getObject("joined_at", LocalDateTime.class)).thenReturn(row.joinedAt());
        return rs;
    }

    private record AccountRow(long id, String userId, String subject, String loginId,
                              String displayName, String userStatus, String roleCode,
                              String membershipStatus, LocalDateTime joinedAt) {
    }

    private record SqlUpdate(String sql, Object[] args) {
    }
}
