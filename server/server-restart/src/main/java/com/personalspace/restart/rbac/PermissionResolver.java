package com.personalspace.restart.rbac;

import com.personalspace.restart.directory.DirectoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 权限解析：以 SSO 的 {@code rbac_*} 表为权威源，按 60 秒 TTL 缓存。
 *
 * <p>只读访问 {@code sso_core}；任何写入都通过 SSO 内部管理 API。查询失败时优先使用
 * 最近一次缓存；无缓存则返回空权限（安全优先，拒绝访问）。</p>
 */
@Service
public class PermissionResolver {

    private static final Logger log = LoggerFactory.getLogger(PermissionResolver.class);
    private static final String TENANT_ID = "t_personal";
    private static final String ADMIN_ROLE = "tenant_admin";
    private static final String ALL_PERMISSION = "*:*:*";
    private static final Duration TTL = Duration.ofSeconds(60);

    private final JdbcTemplate jdbc;
    private final DirectoryService directory;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public PermissionResolver(DirectoryService directory) {
        this.directory = directory;
        this.jdbc = directory.reader();
    }

    /** 测试与显式失效使用。 */
    PermissionResolver(JdbcTemplate jdbc, DirectoryService directory) {
        this.directory = directory;
        this.jdbc = jdbc;
    }

    public PermissionSnapshot resolve(String subject) {
        if (subject == null || subject.isBlank()) {
            return PermissionSnapshot.empty();
        }
        Cached cached = cache.get(subject);
        if (cached != null && cached.expiresAt().isAfter(Instant.now())) {
            return cached.snapshot();
        }
        try {
            PermissionSnapshot snapshot = load(subject);
            cache.put(subject, new Cached(snapshot, Instant.now().plus(TTL)));
            return snapshot;
        } catch (DataAccessException ex) {
            if (cached != null) {
                log.warn("权限查询失败，使用过期缓存: subject={}, error={}", subject, ex.getMessage());
                return cached.snapshot();
            }
            log.warn("权限查询失败且无缓存，按无权限处理: subject={}, error={}", subject, ex.getMessage());
            return PermissionSnapshot.empty();
        }
    }

    public void evict(String subject) {
        if (subject != null) {
            cache.remove(subject);
        }
    }

    public void evictAll() {
        cache.clear();
    }

    public static boolean has(PermissionSnapshot snapshot, String required) {
        if (required == null || required.isBlank()) {
            return true;
        }
        for (String granted : snapshot.permissions()) {
            if (ALL_PERMISSION.equals(granted) || matches(granted, required)) {
                return true;
            }
        }
        return false;
    }

    /** 逐段匹配，授予侧支持 {@code *}。 */
    static boolean matches(String granted, String required) {
        String[] expected = required.split(":");
        String[] actual = granted.split(":");
        if (expected.length != actual.length) {
            return granted.equals(required);
        }
        for (int i = 0; i < expected.length; i++) {
            if (!"*".equals(actual[i]) && !actual[i].equals(expected[i])) {
                return false;
            }
        }
        return true;
    }

    private PermissionSnapshot load(String subject) {
        Optional<DirectoryService.Member> member = directory.findActiveMember(subject);
        if (member.isEmpty()) {
            return PermissionSnapshot.empty();
        }
        List<String> roles = jdbc.queryForList("""
                SELECT DISTINCT mr.role_code
                FROM rbac_membership_role mr
                JOIN membership m ON m.id = mr.membership_id
                WHERE m.tenant_id = ? AND m.sub = ? AND m.status = 'active' AND m.deleted_at IS NULL
                ORDER BY mr.role_code
                """, String.class, TENANT_ID, subject);
        if (roles.isEmpty()) {
            roles = new ArrayList<>();
            String fallback = member.get().roleCode();
            if (fallback != null && !fallback.isBlank()) {
                roles.add(fallback);
            }
        }

        List<String> permissions;
        if (roles.contains(ADMIN_ROLE)) {
            permissions = List.of(ALL_PERMISSION);
        } else if (roles.isEmpty()) {
            permissions = List.of();
        } else {
            String placeholders = String.join(",", java.util.Collections.nCopies(roles.size(), "?"));
            List<Object> args = new ArrayList<>();
            args.add(TENANT_ID);
            args.addAll(roles);
            permissions = jdbc.queryForList("""
                    SELECT DISTINCT rp.perm_code
                    FROM rbac_role_permission rp
                    JOIN rbac_permission p ON p.perm_code = rp.perm_code AND p.status = 'active'
                    WHERE rp.tenant_id = ? AND rp.role_code IN (""" + placeholders + """
                    )
                    ORDER BY rp.perm_code
                    """, String.class, args.toArray());
        }

        List<String> appScopes = new ArrayList<>();
        List<String> moduleScopes = new ArrayList<>();
        if (!roles.contains(ADMIN_ROLE) && !roles.isEmpty()) {
            String placeholders = String.join(",", java.util.Collections.nCopies(roles.size(), "?"));
            List<Object> args = new ArrayList<>();
            args.add(TENANT_ID);
            args.addAll(roles);
            jdbc.query("""
                    SELECT DISTINCT scope_type, scope_code
                    FROM rbac_role_scope
                    WHERE tenant_id = ? AND role_code IN (""" + placeholders + """
                    )
                    """, (rs, rowNum) -> {
                if ("APP".equals(rs.getString("scope_type"))) {
                    appScopes.add(rs.getString("scope_code"));
                } else {
                    moduleScopes.add(rs.getString("scope_code"));
                }
                return null;
            }, args.toArray());
        }

        List<AppAccess> allApps = jdbc.query("""
                SELECT app_code, client_name FROM oidc_client
                WHERE tenant_id = ? AND status = 'active' AND deleted_at IS NULL
                ORDER BY app_code
                """, (rs, rowNum) -> new AppAccess(rs.getString("app_code"), rs.getString("client_name")),
                TENANT_ID);
        List<AppAccess> apps;
        if (roles.contains(ADMIN_ROLE) || appScopes.isEmpty()) {
            apps = allApps;
        } else {
            Set<String> allowed = new LinkedHashSet<>(appScopes);
            apps = allApps.stream().filter(app -> allowed.contains(app.appCode())).toList();
        }

        Long version = jdbc.query("SELECT version FROM rbac_version WHERE tenant_id = ?",
                rs -> rs.next() ? rs.getLong(1) : null, TENANT_ID);
        return new PermissionSnapshot(
                subject, List.copyOf(roles), List.copyOf(permissions), apps,
                List.copyOf(appScopes), List.copyOf(moduleScopes), version == null ? 1L : version);
    }

    public record AppAccess(String appCode, String name) {
    }

    public record PermissionSnapshot(String subject, List<String> roles, List<String> permissions,
                                     List<AppAccess> apps, List<String> appScopes,
                                     List<String> moduleScopes, long version) {

        static PermissionSnapshot empty() {
            return new PermissionSnapshot("", List.of(), List.of(), List.of(), List.of(), List.of(), 1L);
        }

        public boolean admin() {
            return roles.contains(ADMIN_ROLE) || permissions.contains(ALL_PERMISSION);
        }
    }

    private record Cached(PermissionSnapshot snapshot, Instant expiresAt) {
    }
}
