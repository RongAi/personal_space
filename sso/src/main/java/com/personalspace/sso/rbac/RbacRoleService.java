package com.personalspace.sso.rbac;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 租户角色、角色权限与成员多角色授权。 */
@Service
public class RbacRoleService {

    private static final String TENANT_ID = "t_personal";
    private static final String ADMIN_ROLE = "tenant_admin";
    private static final List<String> TENANT_ADMIN_PERMISSIONS = List.of("*:*:*");
    private static final Set<String> STATUSES = Set.of("active", "disabled");
    private static final Set<String> SCOPE_TYPES = Set.of("APP", "MODULE");

    private static final String SELECT_ROLE = """
            SELECT r.id, r.role_code, r.name, r.description, r.builtin, r.status, r.version,
                   r.created_at, r.updated_at,
                   (SELECT COUNT(DISTINCT m.id)
                      FROM membership m
                     WHERE m.tenant_id = r.tenant_id AND m.status = 'active' AND m.deleted_at IS NULL
                       AND (m.role_code = r.role_code
                            OR EXISTS (SELECT 1 FROM rbac_membership_role mr
                                        WHERE mr.membership_id = m.id AND mr.role_code = r.role_code))
                   ) AS member_count,
                   (SELECT COUNT(*) FROM rbac_role_permission rp
                     WHERE rp.tenant_id = r.tenant_id AND rp.role_code = r.role_code) AS permission_count
            FROM rbac_role r
            WHERE r.tenant_id = ?
            """;

    private final JdbcTemplate jdbc;
    private final RbacAudit audit;
    private final RbacVersionService versions;

    public RbacRoleService(JdbcTemplate jdbc, RbacAudit audit, RbacVersionService versions) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.versions = versions;
    }

    public List<RoleView> list(String status) {
        StringBuilder sql = new StringBuilder(SELECT_ROLE);
        List<Object> args = new ArrayList<>();
        args.add(TENANT_ID);
        if (status != null && !status.isBlank()) {
            sql.append(" AND r.status = ?");
            args.add(normalizeStatus(status));
        }
        sql.append(" ORDER BY r.builtin DESC, r.created_at, r.role_code");
        return jdbc.query(sql.toString(), (rs, rowNum) -> mapRole(rs), args.toArray());
    }

    public RoleDetail find(String roleCode) {
        return new RoleDetail(findRole(roleCode), permissionsOf(roleCode));
    }

    @Transactional
    public RoleDetail create(String actor, RoleInput input) {
        String roleCode = RbacCodes.code(input.roleCode(), "角色编码");
        String name = RbacCodes.text(input.name(), "角色名称", 64);
        String description = RbacCodes.optionalText(input.description(), 200);
        String status = input.status() == null || input.status().isBlank()
                ? "active" : normalizeStatus(input.status());
        List<String> permissions = input.permissions() == null
                ? List.of() : validatePermissions(input.permissions());
        List<ScopeView> scopes = normalizeScopes(input.scopes());
        try {
            jdbc.update("""
                    INSERT INTO rbac_role
                        (tenant_id, role_code, name, description, builtin, status, version, created_by)
                    VALUES (?, ?, ?, ?, 0, ?, 1, ?)
                    """, TENANT_ID, roleCode, name, description, status,
                    RbacAudit.normalizeActor(actor));
        } catch (DuplicateKeyException ex) {
            throw RbacException.conflict("ROLE_EXISTS", "角色编码已存在");
        }
        replacePermissionsInternal(roleCode, permissions, actor);
        replaceScopesInternal(roleCode, scopes);
        audit.record(actor, "role_create", "role", roleCode,
                Map.of("permissions", permissions.size(), "scopes", scopes.size()));
        versions.bump();
        return find(roleCode);
    }

    @Transactional
    public RoleDetail update(String actor, String roleCode, RoleUpdate input) {
        RoleView existing = findRole(roleCode);
        String name = input.name() == null || input.name().isBlank()
                ? existing.name() : RbacCodes.text(input.name(), "角色名称", 64);
        String description = input.description() == null
                ? existing.description() : RbacCodes.optionalText(input.description(), 200);
        String status = input.status() == null || input.status().isBlank()
                ? existing.status() : normalizeStatus(input.status());
        long expectedVersion = input.version() == null ? existing.version() : input.version();

        int updated = jdbc.update("""
                UPDATE rbac_role
                SET name = ?, description = ?, status = ?, version = version + 1
                WHERE tenant_id = ? AND role_code = ? AND version = ?
                """, name, description, status, TENANT_ID, existing.roleCode(), expectedVersion);
        if (updated != 1) {
            throw RbacException.conflict("VERSION_CONFLICT", "角色已被其他操作修改，请刷新后重试");
        }

        if (input.permissions() != null) {
            if (ADMIN_ROLE.equals(existing.roleCode())) {
                throw RbacException.conflict("BUILTIN_PROTECTED", "租户管理员固定拥有全部权限");
            }
            replacePermissionsInternal(existing.roleCode(), validatePermissions(input.permissions()), actor);
        }
        if (input.scopes() != null) {
            replaceScopesInternal(existing.roleCode(), normalizeScopes(input.scopes()));
        }
        audit.record(actor, "role_update", "role", existing.roleCode(), Map.of("status", status));
        versions.bump();
        return find(existing.roleCode());
    }

    @Transactional
    public void delete(String actor, String roleCode, Long version) {
        RoleView existing = findRole(roleCode);
        if (existing.builtin()) {
            throw RbacException.conflict("BUILTIN_PROTECTED", "内置角色不可删除");
        }
        long expectedVersion = version == null ? existing.version() : version;
        Integer members = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT membership_id) FROM rbac_membership_role
                WHERE tenant_id = ? AND role_code = ?
                """, Integer.class, TENANT_ID, existing.roleCode());
        if (members != null && members > 0) {
            throw RbacException.conflict("ROLE_IN_USE", "角色仍分配给成员，请先解除授权");
        }
        int deleted = jdbc.update("""
                DELETE FROM rbac_role
                WHERE tenant_id = ? AND role_code = ? AND version = ?
                """, TENANT_ID, existing.roleCode(), expectedVersion);
        if (deleted != 1) {
            throw RbacException.conflict("VERSION_CONFLICT", "角色已被其他操作修改，请刷新后重试");
        }
        audit.record(actor, "role_delete", "role", existing.roleCode(), Map.of());
        versions.bump();
    }

    public List<String> permissionsOf(String roleCode) {
        findRole(roleCode);
        return permissionsOfExisting(roleCode);
    }

    @Transactional
    public List<String> replacePermissions(String actor, String roleCode, List<String> permissions) {
        RoleView existing = findRole(roleCode);
        if (ADMIN_ROLE.equals(existing.roleCode())) {
            throw RbacException.conflict("BUILTIN_PROTECTED", "租户管理员固定拥有全部权限");
        }
        List<String> validated = validatePermissions(permissions);
        replacePermissionsInternal(existing.roleCode(), validated, actor);
        jdbc.update("UPDATE rbac_role SET version = version + 1 WHERE tenant_id = ? AND role_code = ?",
                TENANT_ID, existing.roleCode());
        audit.record(actor, "role_permission_change", "role", existing.roleCode(),
                Map.of("permissions", validated.size()));
        versions.bump();
        return validated;
    }

    public MemberRoles memberRoles(long membershipId) {
        MembershipRow member = findMember(membershipId);
        List<String> roles = rolesOfMembership(membershipId, member.roleCode());
        return new MemberRoles(membershipId, roles, unionPermissions(roles), versions.current());
    }

    @Transactional
    public MemberRoles replaceMemberRoles(String actor, long membershipId, MemberRolesInput input) {
        MembershipRow member = findMemberForUpdate(membershipId);
        if (!"active".equals(member.status())) {
            throw RbacException.conflict("MEMBER_INACTIVE", "仅可给有效成员分配角色");
        }
        List<String> desired = input.roles() == null
                ? List.of()
                : input.roles().stream()
                    .filter(r -> r != null && !r.isBlank())
                    .map(String::trim)
                    .distinct()
                    .sorted()
                    .toList();
        if (!desired.isEmpty()) {
            validateExistingRoles(desired);
        }
        List<String> current = rolesOfMembership(membershipId, member.roleCode());
        if (current.contains(ADMIN_ROLE) && !desired.contains(ADMIN_ROLE)) {
            ensureAdminRemains(membershipId);
        }

        jdbc.update("DELETE FROM rbac_membership_role WHERE tenant_id = ? AND membership_id = ?",
                TENANT_ID, membershipId);
        for (String role : desired) {
            jdbc.update("""
                    INSERT INTO rbac_membership_role
                        (tenant_id, membership_id, role_code, assigned_by)
                    VALUES (?, ?, ?, ?)
                    """, TENANT_ID, membershipId, role, RbacAudit.normalizeActor(actor));
        }
        // 兼容旧门禁：主角色仅保留 tenant_admin，其余统一回落为 member
        String primary = desired.contains(ADMIN_ROLE) ? ADMIN_ROLE : "member";
        jdbc.update("UPDATE membership SET role_code = ? WHERE tenant_id = ? AND id = ?",
                primary, TENANT_ID, membershipId);

        audit.record(actor, "member_role_change", "membership", String.valueOf(membershipId),
                Map.of("roles", desired));
        versions.bump();
        return new MemberRoles(membershipId, desired, unionPermissions(desired), versions.current());
    }

    private RoleView findRole(String roleCode) {
        List<RoleView> rows = jdbc.query(SELECT_ROLE + " AND r.role_code = ?",
                (rs, rowNum) -> mapRole(rs), TENANT_ID, roleCode);
        if (rows.isEmpty()) {
            throw RbacException.notFound("角色不存在");
        }
        return rows.get(0);
    }

    private List<String> permissionsOfExisting(String roleCode) {
        if (ADMIN_ROLE.equals(roleCode)) {
            return TENANT_ADMIN_PERMISSIONS;
        }
        return jdbc.queryForList("""
                SELECT perm_code FROM rbac_role_permission
                WHERE tenant_id = ? AND role_code = ? ORDER BY perm_code
                """, String.class, TENANT_ID, roleCode);
    }

    private List<String> unionPermissions(List<String> roles) {
        if (roles.contains(ADMIN_ROLE)) {
            return TENANT_ADMIN_PERMISSIONS;
        }
        if (roles.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", Collections.nCopies(roles.size(), "?"));
        List<Object> args = new ArrayList<>();
        args.add(TENANT_ID);
        args.addAll(roles);
        return jdbc.queryForList("""
                SELECT DISTINCT perm_code FROM rbac_role_permission
                WHERE tenant_id = ? AND role_code IN (""" + placeholders + ") ORDER BY perm_code",
                String.class, args.toArray());
    }

    private List<String> rolesOfMembership(long membershipId, String fallbackRoleCode) {
        List<String> roles = jdbc.queryForList("""
                SELECT role_code FROM rbac_membership_role
                WHERE tenant_id = ? AND membership_id = ? ORDER BY role_code
                """, String.class, TENANT_ID, membershipId);
        if (!roles.isEmpty()) {
            return roles;
        }
        if (fallbackRoleCode == null || fallbackRoleCode.isBlank()) {
            return List.of();
        }
        Integer exists = jdbc.queryForObject("""
                SELECT COUNT(*) FROM rbac_role WHERE tenant_id = ? AND role_code = ?
                """, Integer.class, TENANT_ID, fallbackRoleCode);
        return exists != null && exists > 0 ? List.of(fallbackRoleCode) : List.of();
    }

    private MembershipRow findMember(long membershipId) {
        List<MembershipRow> rows = jdbc.query("""
                SELECT id, role_code, status FROM membership
                WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new MembershipRow(
                rs.getLong("id"), rs.getString("role_code"), rs.getString("status")),
                TENANT_ID, membershipId);
        if (rows.isEmpty()) {
            throw RbacException.notFound("成员不存在");
        }
        return rows.get(0);
    }

    private MembershipRow findMemberForUpdate(long membershipId) {
        List<MembershipRow> rows = jdbc.query("""
                SELECT id, role_code, status FROM membership
                WHERE tenant_id = ? AND id = ? AND deleted_at IS NULL FOR UPDATE
                """, (rs, rowNum) -> new MembershipRow(
                rs.getLong("id"), rs.getString("role_code"), rs.getString("status")),
                TENANT_ID, membershipId);
        if (rows.isEmpty()) {
            throw RbacException.notFound("成员不存在");
        }
        return rows.get(0);
    }

    private void ensureAdminRemains(long membershipId) {
        Integer others = jdbc.queryForObject("""
                SELECT COUNT(DISTINCT m.id)
                FROM membership m
                JOIN app_user u ON u.user_id = m.user_id AND u.deleted_at IS NULL
                WHERE m.tenant_id = ? AND m.id <> ?
                  AND m.status = 'active' AND m.deleted_at IS NULL AND u.status = 'active'
                  AND (m.role_code = 'tenant_admin'
                       OR EXISTS (SELECT 1 FROM rbac_membership_role mr
                                   WHERE mr.membership_id = m.id AND mr.role_code = 'tenant_admin'))
                  AND EXISTS (SELECT 1 FROM user_credential c
                               WHERE c.user_id = u.user_id AND c.identity_type = 'password'
                                 AND c.status = 'active')
                """, Integer.class, TENANT_ID, membershipId);
        if (others == null || others == 0) {
            throw RbacException.conflict("LAST_ADMIN_REQUIRED", "至少需要保留一名有效管理员");
        }
    }

    private void validateExistingRoles(List<String> roles) {
        String placeholders = String.join(",", Collections.nCopies(roles.size(), "?"));
        List<Object> args = new ArrayList<>();
        args.add(TENANT_ID);
        args.addAll(roles);
        List<String> found = jdbc.queryForList("""
                SELECT role_code FROM rbac_role
                WHERE tenant_id = ? AND status = 'active' AND role_code IN (""" + placeholders + ")",
                String.class, args.toArray());
        if (found.size() != roles.size()) {
            List<String> missing = roles.stream().filter(r -> !found.contains(r)).toList();
            throw RbacException.badRequest("VALIDATION_FAILED", "角色不存在或已停用: " + missing);
        }
    }

    private List<String> validatePermissions(List<String> permissions) {
        List<String> distinct = new ArrayList<>(new LinkedHashSet<>(
                permissions == null ? List.of() : permissions.stream()
                        .filter(p -> p != null && !p.isBlank())
                        .map(String::trim)
                        .toList()));
        if (distinct.isEmpty()) {
            return distinct;
        }
        String placeholders = String.join(",", Collections.nCopies(distinct.size(), "?"));
        List<String> found = jdbc.queryForList(
                "SELECT perm_code FROM rbac_permission WHERE perm_code IN (" + placeholders + ")",
                String.class, distinct.toArray());
        if (found.size() != distinct.size()) {
            List<String> missing = distinct.stream().filter(p -> !found.contains(p)).toList();
            throw RbacException.badRequest("VALIDATION_FAILED", "权限点不存在: " + missing);
        }
        return distinct;
    }

    private void replacePermissionsInternal(String roleCode, List<String> permissions, String actor) {
        jdbc.update("DELETE FROM rbac_role_permission WHERE tenant_id = ? AND role_code = ?",
                TENANT_ID, roleCode);
        for (String permCode : permissions) {
            jdbc.update("""
                    INSERT INTO rbac_role_permission (tenant_id, role_code, perm_code, created_by)
                    VALUES (?, ?, ?, ?)
                    """, TENANT_ID, roleCode, permCode, RbacAudit.normalizeActor(actor));
        }
    }

    private List<ScopeView> normalizeScopes(List<ScopeView> scopes) {
        if (scopes == null) {
            return List.of();
        }
        List<ScopeView> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (ScopeView scope : scopes) {
            if (scope == null || scope.type() == null || scope.code() == null) {
                continue;
            }
            String type = scope.type().trim().toUpperCase(Locale.ROOT);
            if (!SCOPE_TYPES.contains(type)) {
                throw RbacException.badRequest("VALIDATION_FAILED", "scope type 仅支持 APP / MODULE");
            }
            String code = RbacCodes.code(scope.code(), "数据范围编码");
            if (seen.add(type + ":" + code)) {
                result.add(new ScopeView(type, code));
            }
        }
        return result;
    }

    private void replaceScopesInternal(String roleCode, List<ScopeView> scopes) {
        jdbc.update("DELETE FROM rbac_role_scope WHERE tenant_id = ? AND role_code = ?",
                TENANT_ID, roleCode);
        for (ScopeView scope : scopes) {
            jdbc.update("""
                    INSERT INTO rbac_role_scope (tenant_id, role_code, scope_type, scope_code)
                    VALUES (?, ?, ?, ?)
                    """, TENANT_ID, roleCode, scope.type(), scope.code());
        }
    }

    private RoleView mapRole(ResultSet rs) throws SQLException {
        String roleCode = rs.getString("role_code");
        long permissionCount = ADMIN_ROLE.equals(roleCode)
                ? queryLong("SELECT COUNT(*) FROM rbac_permission WHERE status = 'active'")
                : rs.getLong("permission_count");
        List<ScopeView> scopes = jdbc.query("""
                SELECT scope_type, scope_code FROM rbac_role_scope
                WHERE tenant_id = ? AND role_code = ? ORDER BY scope_type, scope_code
                """, (r, rowNum) -> new ScopeView(r.getString("scope_type"), r.getString("scope_code")),
                TENANT_ID, roleCode);
        return new RoleView(
                rs.getLong("id"),
                roleCode,
                rs.getString("name"),
                rs.getString("description"),
                rs.getBoolean("builtin"),
                rs.getString("status"),
                rs.getLong("version"),
                rs.getLong("member_count"),
                permissionCount,
                scopes,
                rs.getObject("created_at", LocalDateTime.class),
                rs.getObject("updated_at", LocalDateTime.class));
    }

    private long queryLong(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }

    private static String normalizeStatus(String value) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (!STATUSES.contains(normalized)) {
            throw RbacException.badRequest("VALIDATION_FAILED", "status 仅支持 active / disabled");
        }
        return normalized;
    }

    public record ScopeView(String type, String code) {
    }

    public record RoleInput(String roleCode, String name, String description, String status,
                            List<String> permissions, List<ScopeView> scopes) {
    }

    public record RoleUpdate(String name, String description, String status, Long version,
                             List<String> permissions, List<ScopeView> scopes) {
    }

    public record RoleView(long id, String roleCode, String name, String description, boolean builtin,
                           String status, long version, long memberCount, long permissionCount,
                           List<ScopeView> scopes, LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record RoleDetail(RoleView role, List<String> permissions) {
    }

    public record MemberRolesInput(List<String> roles, Long version) {
    }

    public record MemberRoles(long membershipId, List<String> roles, List<String> permissions,
                              long version) {
    }

    private record MembershipRow(long id, String roleCode, String status) {
    }
}
