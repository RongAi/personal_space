package com.personalspace.sso.account;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** 租户管理员账号维护；所有写操作由 SSO 主数据源在同一事务内完成。 */
@Service
public class ManagedAccountService {

    private static final String TENANT_ID = "t_personal";
    private static final String DEFAULT_PASSWORD = "Abc23#$";

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public ManagedAccountService(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public CreatedUser create(String actor, String loginId, String displayName, String roleCode) {
        requireAdmin(actor);
        String normalizedLoginId = normalizeLoginId(loginId);
        String normalizedDisplayName = normalizeDisplayName(displayName);
        String normalizedRole = normalizeRole(roleCode);
        String userId = UUID.randomUUID().toString();
        try {
            jdbc.update("""
                    INSERT INTO app_user (user_id, login_id, display_name_masked, status, created_by)
                    VALUES (?, ?, ?, 'active', ?)
                    """, userId, normalizedLoginId, normalizedDisplayName, actor);
            jdbc.update("""
                    INSERT INTO user_credential
                        (user_id, identity_type, identity_value_hash, password_hash,
                         password_algo, pwd_changed_at, status, created_by)
                    VALUES (?, 'password', ?, ?, 'bcrypt', CURRENT_TIMESTAMP(3), 'active', ?)
                    """, userId,
                    JdbcAccountService.sha256(normalizedLoginId.toLowerCase(Locale.ROOT)),
                    passwordEncoder.encode(DEFAULT_PASSWORD), actor);
            jdbc.update("""
                    INSERT INTO membership
                        (tenant_id, user_id, sub, username, role_code, status, created_by)
                    VALUES (?, ?, ?, ?, ?, 'active', ?)
                    """, TENANT_ID, userId, normalizedLoginId, normalizedLoginId, normalizedRole, actor);
            return new CreatedUser(findBySubject(normalizedLoginId).toUser(), DEFAULT_PASSWORD);
        } catch (DuplicateKeyException ex) {
            throw ManagedAccountException.conflict("LOGIN_ID_EXISTS", "登录账号已存在");
        }
    }

    @Transactional
    public ManagedUser update(String actor, long membershipId, String displayName,
                              String roleCode, String status) {
        requireAdmin(actor);
        String normalizedDisplayName = normalizeDisplayName(displayName);
        String normalizedRole = normalizeRole(roleCode);
        String normalizedStatus = normalizeStatus(status);
        lockTenant();
        TargetAccount target = findById(membershipId);
        ensureAdminRemains(target, normalizedRole, normalizedStatus);

        int userUpdated = jdbc.update("""
                UPDATE app_user SET display_name_masked = ?, status = ?
                WHERE user_id = ? AND deleted_at IS NULL
                """, normalizedDisplayName, normalizedStatus, target.userId());
        int memberUpdated = jdbc.update("""
                UPDATE membership SET role_code = ?
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, normalizedRole, membershipId, TENANT_ID);
        if (userUpdated != 1 || memberUpdated != 1) {
            throw ManagedAccountException.notFound();
        }
        return findById(membershipId).toUser();
    }

    @Transactional
    public void delete(String actor, long membershipId) {
        requireAdmin(actor);
        lockTenant();
        TargetAccount target = findById(membershipId);
        if (target.subject().equals(actor)) {
            throw ManagedAccountException.conflict("SELF_DELETE_FORBIDDEN", "不能删除当前登录账号");
        }
        ensureAdminRemains(target, "member", "disabled");

        int memberUpdated = jdbc.update("""
                UPDATE membership
                SET status = 'removed', deleted_token = id,
                    deleted_at = CURRENT_TIMESTAMP(3), deleted_by = ?
                WHERE id = ? AND tenant_id = ? AND deleted_at IS NULL
                """, actor, membershipId, TENANT_ID);
        int userUpdated = jdbc.update("""
                UPDATE app_user
                SET status = 'disabled', deleted_at = CURRENT_TIMESTAMP(3), deleted_by = ?
                WHERE user_id = ? AND deleted_at IS NULL
                """, actor, target.userId());
        jdbc.update("""
                UPDATE user_credential SET status = 'disabled'
                WHERE user_id = ? AND identity_type = 'password'
                """, target.userId());
        if (memberUpdated != 1 || userUpdated != 1) {
            throw ManagedAccountException.notFound();
        }
    }

    @Transactional
    public String resetPassword(String actor, long membershipId) {
        requireAdmin(actor);
        TargetAccount target = findById(membershipId);
        int updated = jdbc.update("""
                UPDATE user_credential
                SET password_hash = ?, password_algo = 'bcrypt', pwd_changed_at = CURRENT_TIMESTAMP(3)
                WHERE user_id = ? AND identity_type = 'password' AND status = 'active'
                """, passwordEncoder.encode(DEFAULT_PASSWORD), target.userId());
        if (updated != 1) {
            throw ManagedAccountException.conflict(
                    "PASSWORD_CREDENTIAL_UNAVAILABLE", "账号没有可用的密码凭据");
        }
        return DEFAULT_PASSWORD;
    }

    private void requireAdmin(String actor) {
        if (actor == null || actor.isBlank()) {
            throw ManagedAccountException.forbidden("需要有效管理员身份");
        }
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM membership m
                JOIN app_user u ON u.user_id = m.user_id AND u.deleted_at IS NULL
                WHERE m.tenant_id = ? AND m.sub = ? AND m.role_code = 'tenant_admin'
                  AND m.status = 'active' AND m.deleted_at IS NULL AND u.status = 'active'
                """, Integer.class, TENANT_ID, actor);
        if (count == null || count != 1) {
            throw ManagedAccountException.forbidden("需要管理员权限");
        }
    }

    private void lockTenant() {
        String tenant = jdbc.queryForObject(
                "SELECT tenant_id FROM tenant WHERE tenant_id = ? FOR UPDATE", String.class, TENANT_ID);
        if (!TENANT_ID.equals(tenant)) {
            throw new IllegalStateException("默认租户不可用");
        }
    }

    private void ensureAdminRemains(TargetAccount target, String newRole, String newStatus) {
        boolean activeAdmin = target.activeAdmin();
        boolean remainsActiveAdmin = "tenant_admin".equals(newRole) && "active".equals(newStatus);
        if (!activeAdmin || remainsActiveAdmin) {
            return;
        }
        Integer others = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM membership m
                JOIN app_user u ON u.user_id = m.user_id AND u.deleted_at IS NULL
                WHERE m.tenant_id = ? AND m.id <> ? AND m.role_code = 'tenant_admin'
                  AND m.status = 'active' AND m.deleted_at IS NULL AND u.status = 'active'
                  AND EXISTS (
                      SELECT 1 FROM user_credential c
                      WHERE c.user_id = u.user_id AND c.identity_type = 'password'
                        AND c.status = 'active'
                  )
                """, Integer.class, TENANT_ID, target.id());
        if (others == null || others == 0) {
            throw ManagedAccountException.conflict("LAST_ADMIN_REQUIRED", "至少需要保留一名有效管理员");
        }
    }

    private TargetAccount findById(long membershipId) {
        return findOne("""
                SELECT m.id, m.user_id, m.sub, m.role_code, m.status AS membership_status,
                       m.joined_at, u.login_id, u.display_name_masked, u.status AS user_status
                FROM membership m
                JOIN app_user u ON u.user_id = m.user_id AND u.deleted_at IS NULL
                WHERE m.tenant_id = ? AND m.id = ? AND m.deleted_at IS NULL
                """, TENANT_ID, membershipId);
    }

    private TargetAccount findBySubject(String subject) {
        return findOne("""
                SELECT m.id, m.user_id, m.sub, m.role_code, m.status AS membership_status,
                       m.joined_at, u.login_id, u.display_name_masked, u.status AS user_status
                FROM membership m
                JOIN app_user u ON u.user_id = m.user_id AND u.deleted_at IS NULL
                WHERE m.tenant_id = ? AND m.sub = ? AND m.deleted_at IS NULL
                """, TENANT_ID, subject);
    }

    private TargetAccount findOne(String sql, Object... args) {
        List<TargetAccount> rows = jdbc.query(sql, this::mapTarget, args);
        if (rows.size() != 1) {
            throw ManagedAccountException.notFound();
        }
        return rows.get(0);
    }

    private TargetAccount mapTarget(ResultSet rs, int rowNum) throws SQLException {
        return new TargetAccount(
                rs.getLong("id"), rs.getString("user_id"), rs.getString("sub"),
                rs.getString("login_id"), rs.getString("display_name_masked"),
                rs.getString("user_status"), rs.getString("role_code"),
                rs.getString("membership_status"), rs.getObject("joined_at", LocalDateTime.class));
    }

    private static String normalizeLoginId(String loginId) {
        try {
            return JdbcAccountService.normalizeRegistrationLoginId(loginId);
        } catch (JdbcAccountService.RegistrationException ex) {
            throw ManagedAccountException.badRequest(ex.getMessage());
        }
    }

    private static String normalizeDisplayName(String displayName) {
        try {
            return JdbcAccountService.normalizeDisplayName(displayName);
        } catch (JdbcAccountService.RegistrationException ex) {
            throw ManagedAccountException.badRequest(ex.getMessage());
        }
    }

    private static String normalizeRole(String roleCode) {
        String normalized = roleCode == null ? "" : roleCode.trim();
        if (!normalized.equals("member") && !normalized.equals("tenant_admin")) {
            throw ManagedAccountException.badRequest("角色仅支持 member 或 tenant_admin");
        }
        return normalized;
    }

    private static String normalizeStatus(String status) {
        String normalized = status == null ? "" : status.trim();
        if (!normalized.equals("active") && !normalized.equals("disabled")) {
            throw ManagedAccountException.badRequest("状态仅支持 active 或 disabled");
        }
        return normalized;
    }

    private record TargetAccount(
            long id, String userId, String subject, String loginId, String displayName,
            String userStatus, String roleCode, String membershipStatus, LocalDateTime joinedAt) {
        boolean activeAdmin() {
            return "tenant_admin".equals(roleCode) && "active".equals(membershipStatus)
                    && "active".equals(userStatus);
        }

        ManagedUser toUser() {
            return new ManagedUser(id, loginId, displayName, userStatus, roleCode, joinedAt);
        }
    }

    public record ManagedUser(Long id, String loginId, String displayName, String status,
                              String roleCode, LocalDateTime joinedAt) {
    }

    public record CreatedUser(ManagedUser user, String password) {
    }
}
