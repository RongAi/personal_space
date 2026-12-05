package com.personalspace.sso.rbac;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** 权限点字典维护与自动同步。 */
@Service
public class RbacPermissionService {

    private static final String TENANT_ID = "t_personal";
    private static final Set<String> PERM_TYPES = Set.of("API", "MENU", "BUTTON");
    private static final Set<String> STATUSES = Set.of("active", "disabled");
    private static final Set<String> BASE_ACTIONS = Set.of("read", "create", "update", "delete");
    private static final Pattern SEGMENT = Pattern.compile("\\*|[a-z0-9][a-z0-9_-]{0,23}");

    private static final String SELECT = """
            SELECT perm_code, app_code, module_code, action, name, perm_type, builtin,
                   status, sort_order, created_at, updated_at
            FROM rbac_permission
            WHERE 1 = 1
            """;

    private final JdbcTemplate jdbc;
    private final RbacAudit audit;
    private final RbacVersionService versions;

    public RbacPermissionService(JdbcTemplate jdbc, RbacAudit audit, RbacVersionService versions) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.versions = versions;
    }

    public List<PermissionView> list(String appCode, String moduleCode, String permType, String status) {
        StringBuilder sql = new StringBuilder(SELECT);
        List<Object> args = new ArrayList<>();
        if (appCode != null && !appCode.isBlank()) {
            sql.append(" AND app_code = ?");
            args.add(appCode.trim());
        }
        if (moduleCode != null && !moduleCode.isBlank()) {
            sql.append(" AND module_code = ?");
            args.add(moduleCode.trim());
        }
        if (permType != null && !permType.isBlank()) {
            sql.append(" AND perm_type = ?");
            args.add(permType.trim().toUpperCase(Locale.ROOT));
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toLowerCase(Locale.ROOT));
        }
        sql.append(" ORDER BY app_code, sort_order, module_code, action");
        return jdbc.query(sql.toString(), (rs, rowNum) -> map(rs), args.toArray());
    }

    @Transactional
    public PermissionView create(String actor, PermissionInput input) {
        String appCode = segment(input.appCode(), "应用编码");
        String moduleCode = segment(input.moduleCode() == null || input.moduleCode().isBlank()
                ? "*" : input.moduleCode(), "模块编码");
        String action = segment(input.action(), "动作");
        String permCode = appCode + ":" + moduleCode + ":" + action;
        if (permCode.length() > 96) {
            throw RbacException.badRequest("VALIDATION_FAILED", "权限点编码不能超过 96 个字符");
        }
        String name = RbacCodes.text(input.name(), "权限点名称", 64);
        String permType = normalizePermType(input.permType());
        int sortOrder = input.sortOrder() == null ? 100 : input.sortOrder();

        try {
            jdbc.update("""
                    INSERT INTO rbac_permission
                        (perm_code, app_code, module_code, action, name, perm_type, builtin,
                         status, sort_order, created_by)
                    VALUES (?, ?, ?, ?, ?, ?, 0, 'active', ?, ?)
                    """, permCode, appCode, moduleCode, action, name, permType, sortOrder,
                    RbacAudit.normalizeActor(actor));
        } catch (DuplicateKeyException ex) {
            throw RbacException.conflict("PERMISSION_EXISTS", "权限点已存在");
        }
        audit.record(actor, "permission_create", "permission", permCode,
                Map.of("appCode", appCode, "moduleCode", moduleCode, "action", action));
        versions.bump();
        return find(permCode);
    }

    @Transactional
    public PermissionView update(String actor, String permCode, PermissionUpdate input) {
        PermissionView existing = find(permCode);
        String name = input.name() == null || input.name().isBlank()
                ? existing.name() : RbacCodes.text(input.name(), "权限点名称", 64);
        String permType = input.permType() == null || input.permType().isBlank()
                ? existing.permType() : normalizePermType(input.permType());
        String status = input.status() == null || input.status().isBlank()
                ? existing.status() : normalizeStatus(input.status());
        int sortOrder = input.sortOrder() == null ? existing.sortOrder() : input.sortOrder();
        int updated = jdbc.update("""
                UPDATE rbac_permission
                SET name = ?, perm_type = ?, status = ?, sort_order = ?
                WHERE perm_code = ?
                """, name, permType, status, sortOrder, permCode);
        if (updated != 1) {
            throw RbacException.notFound("权限点不存在");
        }
        audit.record(actor, "permission_update", "permission", permCode, Map.of("status", status));
        versions.bump();
        return find(permCode);
    }

    @Transactional
    public void delete(String actor, String permCode) {
        PermissionView existing = find(permCode);
        if (existing.builtin()) {
            throw RbacException.conflict("BUILTIN_PROTECTED", "内置权限点不可删除");
        }
        Integer referenced = jdbc.queryForObject(
                "SELECT COUNT(*) FROM rbac_role_permission WHERE perm_code = ?",
                Integer.class, permCode);
        if (referenced != null && referenced > 0) {
            throw RbacException.conflict("PERMISSION_IN_USE", "权限点仍被角色引用，请先清理角色权限");
        }
        jdbc.update("DELETE FROM rbac_permission WHERE perm_code = ?", permCode);
        audit.record(actor, "permission_delete", "permission", permCode, Map.of());
        versions.bump();
    }

    /**
     * 从应用与模块注册表补齐基础权限点：
     * 每个应用至少具备 {@code {app}:portal:read}；传入模块时补齐 read/create/update/delete。
     */
    @Transactional
    public SyncResult sync(String actor, SyncInput input) {
        int created = 0;
        List<String> createdCodes = new ArrayList<>();

        List<AppBase> apps = jdbc.query("""
                SELECT app_code, client_name FROM oidc_client
                WHERE tenant_id = ? AND deleted_at IS NULL AND status = 'active'
                ORDER BY app_code
                """, (rs, rowNum) -> new AppBase(rs.getString("app_code"), rs.getString("client_name")),
                TENANT_ID);
        for (AppBase app : apps) {
            if (insertIfAbsent(app.appCode() + ":portal:read", app.appCode(), "portal", "read",
                    app.clientName() + " · 访问门户", 99, actor)) {
                created++;
                createdCodes.add(app.appCode() + ":portal:read");
            }
        }

        if (input != null && input.modules() != null) {
            for (SyncModule module : input.modules()) {
                String appCode = segment(module.appCode(), "应用编码");
                String moduleCode = segment(module.moduleCode(), "模块编码");
                String label = module.name() == null || module.name().isBlank()
                        ? moduleCode : module.name().strip();
                int order = 500;
                for (String action : List.of("read", "create", "update", "delete")) {
                    if (!BASE_ACTIONS.contains(action)) {
                        continue;
                    }
                    String permCode = appCode + ":" + moduleCode + ":" + action;
                    if (insertIfAbsent(permCode, appCode, moduleCode, action,
                            label + " · " + actionLabel(action), order++, actor)) {
                        created++;
                        createdCodes.add(permCode);
                    }
                }
            }
        }

        if (created > 0) {
            audit.record(actor, "permission_sync", "permission", "batch",
                    Map.of("created", created));
            versions.bump();
        }
        return new SyncResult(created, createdCodes, versions.current());
    }

    public PermissionView find(String permCode) {
        List<PermissionView> rows = jdbc.query(SELECT + " AND perm_code = ?",
                (rs, rowNum) -> map(rs), permCode);
        if (rows.isEmpty()) {
            throw RbacException.notFound("权限点不存在");
        }
        return rows.get(0);
    }

    private boolean insertIfAbsent(String permCode, String appCode, String moduleCode, String action,
                                   String name, int sortOrder, String actor) {
        int rows = jdbc.update("""
                INSERT IGNORE INTO rbac_permission
                    (perm_code, app_code, module_code, action, name, perm_type, builtin,
                     status, sort_order, created_by)
                VALUES (?, ?, ?, ?, ?, 'API', 1, 'active', ?, ?)
                """, permCode, appCode, moduleCode, action, name, sortOrder,
                RbacAudit.normalizeActor(actor));
        return rows > 0;
    }

    private static String actionLabel(String action) {
        return switch (action) {
            case "read" -> "查看";
            case "create" -> "新建";
            case "update" -> "编辑";
            case "delete" -> "删除";
            default -> action;
        };
    }

    private PermissionView map(ResultSet rs) throws SQLException {
        return new PermissionView(
                rs.getString("perm_code"),
                rs.getString("app_code"),
                rs.getString("module_code"),
                rs.getString("action"),
                rs.getString("name"),
                rs.getString("perm_type"),
                rs.getBoolean("builtin"),
                rs.getString("status"),
                rs.getInt("sort_order"),
                rs.getObject("created_at", LocalDateTime.class),
                rs.getObject("updated_at", LocalDateTime.class));
    }

    private static String segment(String value, String field) {
        String normalized = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        if (!SEGMENT.matcher(normalized).matches()) {
            throw RbacException.badRequest("VALIDATION_FAILED",
                    field + " 须为 1–24 位小写字母、数字、连字符或 *");
        }
        return normalized;
    }

    private static String normalizePermType(String value) {
        String normalized = value == null || value.isBlank()
                ? "API" : value.trim().toUpperCase(Locale.ROOT);
        if (!PERM_TYPES.contains(normalized)) {
            throw RbacException.badRequest("VALIDATION_FAILED", "permType 仅支持 API / MENU / BUTTON");
        }
        return normalized;
    }

    private static String normalizeStatus(String value) {
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (!STATUSES.contains(normalized)) {
            throw RbacException.badRequest("VALIDATION_FAILED", "status 仅支持 active / disabled");
        }
        return normalized;
    }

    public record PermissionInput(String appCode, String moduleCode, String action, String name,
                                  String permType, Integer sortOrder) {
    }

    public record PermissionUpdate(String name, String permType, String status, Integer sortOrder) {
    }

    public record SyncModule(String appCode, String moduleCode, String name) {
    }

    public record SyncInput(List<SyncModule> modules) {
    }

    public record SyncResult(int created, List<String> createdCodes, long version) {
    }

    public record PermissionView(String permCode, String appCode, String moduleCode, String action,
                                 String name, String permType, boolean builtin, String status,
                                 int sortOrder, LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    private record AppBase(String appCode, String clientName) {
    }
}
