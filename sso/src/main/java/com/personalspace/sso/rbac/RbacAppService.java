package com.personalspace.sso.rbac;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 接入应用（OIDC Client）管理；仅由 SSO 内部管理 API 调用。 */
@Service
public class RbacAppService {

    private static final String TENANT_ID = "t_personal";
    private static final Set<String> APP_TYPES = Set.of("WEB", "MINIPROGRAM", "SERVICE", "MOBILE");
    private static final Set<String> CLIENT_TYPES = Set.of("public", "confidential");
    private static final Set<String> GRANT_TYPES = Set.of(
            "authorization_code", "refresh_token", "client_credentials");
    private static final Set<String> URI_TYPES = Set.of("redirect", "post_logout", "allowed_origin");

    private static final String SELECT_CLIENT = """
            SELECT app_code, client_id, app_type, client_name, description, client_type,
                   require_pkce, pkce_method, grant_types, auth_method, backchannel_logout_uri,
                   status, version, client_secret_hash, created_at, updated_at
            FROM oidc_client
            WHERE tenant_id = ? AND deleted_at IS NULL
            """;

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper mapper;
    private final RbacAudit audit;
    private final RbacVersionService versions;

    public RbacAppService(JdbcTemplate jdbc, PasswordEncoder passwordEncoder,
                          ObjectMapper mapper, RbacAudit audit, RbacVersionService versions) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.mapper = mapper;
        this.audit = audit;
        this.versions = versions;
    }

    public AppPage list(String q, String status, String appType, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        StringBuilder where = new StringBuilder(SELECT_CLIENT);
        List<Object> args = new ArrayList<>();
        args.add(TENANT_ID);
        if (q != null && !q.isBlank()) {
            where.append(" AND (app_code LIKE ? OR client_id LIKE ? OR client_name LIKE ?)");
            String pattern = "%" + q.trim() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toLowerCase(Locale.ROOT));
        }
        if (appType != null && !appType.isBlank()) {
            where.append(" AND app_type = ?");
            args.add(appType.trim().toUpperCase(Locale.ROOT));
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM (" + where + ") t",
                Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(safeSize);
        pageArgs.add((safePage - 1) * safeSize);
        List<AppView> items = jdbc.query(where + " ORDER BY created_at DESC, client_id LIMIT ? OFFSET ?",
                (rs, rowNum) -> toView(rs), pageArgs.toArray());
        return new AppPage(items, total == null ? 0 : total, safePage, safeSize);
    }

    public AppView get(String appCode) {
        return findOne(appCode);
    }

    @Transactional
    public CreatedApp create(String actor, AppInput input) {
        String clientId = RbacCodes.clientId(
                input.clientId() == null || input.clientId().isBlank()
                        ? input.appCode() : input.clientId());
        String appCode = input.appCode() == null || input.appCode().isBlank()
                ? RbacCodes.code(clientId, "appCode")
                : RbacCodes.code(input.appCode(), "appCode");
        String clientName = RbacCodes.text(input.clientName(), "应用名称", 128);
        String description = RbacCodes.optionalText(input.description(), 200);
        String appType = normalizeAppType(input.appType());
        String clientType = normalizeClientType(input.clientType());
        boolean requirePkce = input.requirePkce() == null || input.requirePkce();
        if ("public".equals(clientType) && !requirePkce) {
            throw RbacException.badRequest("VALIDATION_FAILED", "public 客户端必须启用 PKCE");
        }
        List<String> grants = normalizeGrants(input.grantTypes(), clientType);
        List<String> redirectUris = normalizeUris(input.redirectUris(), "回调地址", false);
        if (redirectUris.isEmpty()) {
            throw RbacException.invalidUri("至少配置一条回调地址");
        }
        List<String> postLogoutUris = normalizeUris(input.postLogoutRedirectUris(), "登出回调地址", false);
        List<String> allowedOrigins = normalizeUris(input.allowedOrigins(), "允许来源", true);
        List<String> scopes = normalizeScopes(input.scopes());
        String backchannel = input.backchannelLogoutUri() == null || input.backchannelLogoutUri().isBlank()
                ? null
                : RbacCodes.absoluteUri(input.backchannelLogoutUri(), "Back-Channel Logout 地址", false);

        String secret = null;
        String secretHash = null;
        LocalDateTime secretUpdatedAt = null;
        if ("confidential".equals(clientType)) {
            secret = RbacCodes.newSecret();
            secretHash = passwordEncoder.encode(secret);
            secretUpdatedAt = LocalDateTime.now();
        }

        try {
            jdbc.update("""
                    INSERT INTO oidc_client
                        (tenant_id, app_code, client_id, app_type, client_name, description, client_type,
                         require_pkce, pkce_method, grant_types, auth_method, backchannel_logout_uri,
                         client_secret_hash, client_secret_algo, client_secret_updated_at,
                         status, version, created_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'S256', ?, ?, ?, ?, ?, ?, 'active', 1, ?)
                    """, TENANT_ID, appCode, clientId, appType, clientName, description, clientType,
                    requirePkce, json(grants),
                    "confidential".equals(clientType) ? "client_secret_basic" : "none",
                    backchannel, secretHash, secret == null ? null : "bcrypt", secretUpdatedAt,
                    RbacAudit.normalizeActor(actor));
        } catch (DuplicateKeyException ex) {
            throw RbacException.conflict("APP_EXISTS", "应用编码或 clientId 已存在");
        }
        replaceEndpointsInternal(clientId, redirectUris, postLogoutUris, allowedOrigins);
        replaceScopesInternal(clientId, scopes);

        audit.record(actor, "app_create", "app", appCode,
                Map.of("clientId", clientId, "clientType", clientType, "appType", appType));
        versions.bump();
        return new CreatedApp(findOne(appCode), secret);
    }

    @Transactional
    public AppView update(String actor, String appCode, long version, AppInput input) {
        AppRow existing = findRow(RbacCodes.code(appCode, "appCode"));
        if (input.clientId() != null && !input.clientId().isBlank()
                && !existing.clientId().equals(RbacCodes.clientId(input.clientId()))) {
            throw RbacException.badRequest("VALIDATION_FAILED", "clientId 创建后不可修改");
        }
        if (input.clientType() != null && !input.clientType().isBlank()
                && !existing.clientType().equals(normalizeClientType(input.clientType()))) {
            throw RbacException.badRequest("VALIDATION_FAILED", "客户端类型创建后不可修改");
        }
        String clientName = input.clientName() == null || input.clientName().isBlank()
                ? existing.clientName()
                : RbacCodes.text(input.clientName(), "应用名称", 128);
        String description = input.description() == null
                ? existing.description() : RbacCodes.optionalText(input.description(), 200);
        String appType = input.appType() == null || input.appType().isBlank()
                ? existing.appType() : normalizeAppType(input.appType());
        boolean requirePkce = input.requirePkce() == null ? existing.requirePkce() : input.requirePkce();
        if ("public".equals(existing.clientType()) && !requirePkce) {
            throw RbacException.badRequest("VALIDATION_FAILED", "public 客户端必须启用 PKCE");
        }
        List<String> grants = input.grantTypes() == null
                ? existing.grantTypes()
                : normalizeGrants(input.grantTypes(), existing.clientType());
        String backchannel = input.backchannelLogoutUri() == null
                ? existing.backchannelLogoutUri()
                : (input.backchannelLogoutUri().isBlank() ? null
                    : RbacCodes.absoluteUri(input.backchannelLogoutUri(), "Back-Channel Logout 地址", false));

        int updated = jdbc.update("""
                UPDATE oidc_client
                SET client_name = ?, description = ?, app_type = ?, require_pkce = ?,
                    grant_types = ?, backchannel_logout_uri = ?, version = version + 1
                WHERE tenant_id = ? AND app_code = ? AND version = ? AND deleted_at IS NULL
                """, clientName, description, appType, requirePkce, json(grants), backchannel,
                TENANT_ID, existing.appCode(), version);
        if (updated != 1) {
            throw RbacException.conflict("VERSION_CONFLICT", "应用已被其他操作修改，请刷新后重试");
        }
        audit.record(actor, "app_update", "app", existing.appCode(),
                Map.of("clientId", existing.clientId(), "version", version));
        versions.bump();
        return findOne(existing.appCode());
    }

    @Transactional
    public void delete(String actor, String appCode, long version) {
        AppRow existing = findRow(RbacCodes.code(appCode, "appCode"));
        Integer activeFamilies = jdbc.queryForObject("""
                SELECT COUNT(*) FROM rt_family
                WHERE tenant_id = ? AND client_id = ? AND status = 'active'
                  AND absolute_expires_at > CURRENT_TIMESTAMP(3)
                """, Integer.class, TENANT_ID, existing.clientId());
        if (activeFamilies != null && activeFamilies > 0) {
            throw RbacException.conflict("APP_IN_USE", "应用仍有活跃会话，请先停用并撤销刷新令牌");
        }
        Integer activeCodes = jdbc.queryForObject("""
                SELECT COUNT(*) FROM authorization_code
                WHERE tenant_id = ? AND client_id = ? AND consumed_at IS NULL
                  AND expires_at > CURRENT_TIMESTAMP(3)
                """, Integer.class, TENANT_ID, existing.clientId());
        if (activeCodes != null && activeCodes > 0) {
            throw RbacException.conflict("APP_IN_USE", "应用仍有未消费的授权码");
        }
        int updated = jdbc.update("""
                UPDATE oidc_client
                SET status = 'retired', deleted_at = CURRENT_TIMESTAMP(3), deleted_by = ?,
                    version = version + 1
                WHERE tenant_id = ? AND app_code = ? AND version = ? AND deleted_at IS NULL
                """, RbacAudit.normalizeActor(actor), TENANT_ID, existing.appCode(), version);
        if (updated != 1) {
            throw RbacException.conflict("VERSION_CONFLICT", "应用已被其他操作修改，请刷新后重试");
        }
        audit.record(actor, "app_delete", "app", existing.appCode(),
                Map.of("clientId", existing.clientId()));
        versions.bump();
    }

    @Transactional
    public RotatedSecret rotateSecret(String actor, String appCode) {
        AppRow existing = findRow(RbacCodes.code(appCode, "appCode"));
        if (!"confidential".equals(existing.clientType())) {
            throw RbacException.conflict("SECRET_NOT_APPLICABLE", "public 客户端不使用密钥");
        }
        String secret = RbacCodes.newSecret();
        int updated = jdbc.update("""
                UPDATE oidc_client
                SET client_secret_hash = ?, client_secret_algo = 'bcrypt',
                    client_secret_updated_at = CURRENT_TIMESTAMP(3), version = version + 1
                WHERE tenant_id = ? AND app_code = ? AND deleted_at IS NULL
                """, passwordEncoder.encode(secret), TENANT_ID, existing.appCode());
        if (updated != 1) {
            throw RbacException.notFound("应用不存在");
        }
        audit.record(actor, "app_secret_rotate", "app", existing.appCode(),
                Map.of("clientId", existing.clientId()));
        versions.bump();
        Long version = jdbc.queryForObject(
                "SELECT version FROM oidc_client WHERE tenant_id = ? AND app_code = ?",
                Long.class, TENANT_ID, existing.appCode());
        return new RotatedSecret(secret, version == null ? 1L : version);
    }

    @Transactional
    public AppView changeStatus(String actor, String appCode, String status, long version) {
        AppRow existing = findRow(RbacCodes.code(appCode, "appCode"));
        String target = status == null ? "" : status.trim().toLowerCase(Locale.ROOT);
        if (!target.equals("active") && !target.equals("suspended")) {
            throw RbacException.badRequest("VALIDATION_FAILED", "status 仅支持 active / suspended");
        }
        int updated = jdbc.update("""
                UPDATE oidc_client
                SET status = ?, version = version + 1
                WHERE tenant_id = ? AND app_code = ? AND version = ? AND deleted_at IS NULL
                """, target, TENANT_ID, existing.appCode(), version);
        if (updated != 1) {
            throw RbacException.conflict("VERSION_CONFLICT", "应用已被其他操作修改，请刷新后重试");
        }
        audit.record(actor, "app_status_change", "app", existing.appCode(),
                Map.of("status", target));
        versions.bump();
        return findOne(existing.appCode());
    }

    @Transactional
    public AppView replaceEndpoints(String actor, String appCode, EndpointsInput input) {
        AppRow existing = findRow(RbacCodes.code(appCode, "appCode"));
        List<String> redirectUris = normalizeUris(input.redirectUris(), "回调地址", false);
        if (redirectUris.isEmpty()) {
            throw RbacException.invalidUri("至少配置一条回调地址");
        }
        List<String> postLogoutUris = normalizeUris(input.postLogoutRedirectUris(), "登出回调地址", false);
        List<String> allowedOrigins = normalizeUris(input.allowedOrigins(), "允许来源", true);
        replaceEndpointsInternal(existing.clientId(), redirectUris, postLogoutUris, allowedOrigins);
        bumpVersion(existing.appCode());
        audit.record(actor, "app_update", "app_endpoints", existing.appCode(),
                Map.of("redirectCount", redirectUris.size()));
        versions.bump();
        return findOne(existing.appCode());
    }

    @Transactional
    public AppView replaceScopes(String actor, String appCode, ScopesInput input) {
        AppRow existing = findRow(RbacCodes.code(appCode, "appCode"));
        List<String> scopes = normalizeScopes(input.scopes());
        replaceScopesInternal(existing.clientId(), scopes);
        bumpVersion(existing.appCode());
        audit.record(actor, "app_update", "app_scopes", existing.appCode(),
                Map.of("scopeCount", scopes.size()));
        versions.bump();
        return findOne(existing.appCode());
    }

    private AppView findOne(String appCode) {
        List<AppView> rows = jdbc.query(SELECT_CLIENT + " AND app_code = ?",
                (rs, rowNum) -> toView(rs), TENANT_ID, appCode);
        if (rows.isEmpty()) {
            throw RbacException.notFound("应用不存在");
        }
        return rows.get(0);
    }

    private AppRow findRow(String appCode) {
        List<AppRow> rows = jdbc.query("""
                SELECT id, app_code, client_id, app_type, client_name, description, client_type,
                       require_pkce, grant_types, backchannel_logout_uri, version
                FROM oidc_client
                WHERE tenant_id = ? AND app_code = ? AND deleted_at IS NULL
                """, (rs, rowNum) -> new AppRow(
                rs.getLong("id"),
                rs.getString("app_code"),
                rs.getString("client_id"),
                rs.getString("app_type"),
                rs.getString("client_name"),
                rs.getString("description"),
                rs.getString("client_type"),
                rs.getBoolean("require_pkce"),
                parseJsonList(rs.getString("grant_types")),
                rs.getString("backchannel_logout_uri"),
                rs.getLong("version")), TENANT_ID, appCode);
        if (rows.isEmpty()) {
            throw RbacException.notFound("应用不存在");
        }
        return rows.get(0);
    }

    private void bumpVersion(String appCode) {
        jdbc.update("UPDATE oidc_client SET version = version + 1 WHERE tenant_id = ? AND app_code = ?",
                TENANT_ID, appCode);
    }

    private void replaceEndpointsInternal(String clientId, List<String> redirects,
                                          List<String> postLogout, List<String> origins) {
        jdbc.update("""
                DELETE FROM oidc_client_endpoint
                WHERE tenant_id = ? AND client_id = ? AND uri_type IN ('redirect','post_logout','allowed_origin')
                """, TENANT_ID, clientId);
        insertEndpoints(clientId, "redirect", redirects);
        insertEndpoints(clientId, "post_logout", postLogout);
        insertEndpoints(clientId, "allowed_origin", origins);
    }

    private void insertEndpoints(String clientId, String uriType, List<String> values) {
        for (String value : values) {
            if (!URI_TYPES.contains(uriType)) {
                throw new IllegalStateException("未知端点类型: " + uriType);
            }
            jdbc.update("""
                    INSERT INTO oidc_client_endpoint
                        (tenant_id, client_id, uri_type, uri_value, uri_hash, created_by)
                    VALUES (?, ?, ?, ?, ?, 'internal-admin')
                    """, TENANT_ID, clientId, uriType, value, sha256(value));
        }
    }

    private void replaceScopesInternal(String clientId, List<String> scopes) {
        jdbc.update("DELETE FROM oidc_client_scope WHERE tenant_id = ? AND client_id = ?",
                TENANT_ID, clientId);
        for (String scope : scopes) {
            jdbc.update("""
                    INSERT INTO oidc_client_scope (tenant_id, client_id, scope, created_by)
                    VALUES (?, ?, ?, 'internal-admin')
                    """, TENANT_ID, clientId, scope);
        }
    }

    private AppView toView(ResultSet rs) throws SQLException {
        String clientId = rs.getString("client_id");
        List<String> redirects = new ArrayList<>();
        List<String> postLogout = new ArrayList<>();
        List<String> origins = new ArrayList<>();
        jdbc.query("""
                SELECT uri_type, uri_value FROM oidc_client_endpoint
                WHERE tenant_id = ? AND client_id = ? ORDER BY id
                """, (r, rowNum) -> {
            String type = r.getString("uri_type");
            String value = r.getString("uri_value");
            if ("redirect".equals(type)) {
                redirects.add(value);
            } else if ("post_logout".equals(type)) {
                postLogout.add(value);
            } else if ("allowed_origin".equals(type)) {
                origins.add(value);
            }
            return null;
        }, TENANT_ID, clientId);
        List<String> scopes = jdbc.queryForList("""
                SELECT scope FROM oidc_client_scope
                WHERE tenant_id = ? AND client_id = ? ORDER BY id
                """, String.class, TENANT_ID, clientId);
        return new AppView(
                rs.getString("app_code"),
                clientId,
                rs.getString("client_name"),
                rs.getString("description"),
                rs.getString("app_type"),
                rs.getString("client_type"),
                rs.getBoolean("require_pkce"),
                rs.getString("pkce_method"),
                parseJsonList(rs.getString("grant_types")),
                rs.getString("auth_method"),
                rs.getString("status"),
                redirects,
                postLogout,
                origins,
                scopes,
                rs.getString("backchannel_logout_uri"),
                rs.getLong("version"),
                rs.getString("client_secret_hash") != null,
                rs.getObject("created_at", LocalDateTime.class),
                rs.getObject("updated_at", LocalDateTime.class));
    }

    private List<String> normalizeGrants(List<String> values, String clientType) {
        List<String> grants = RbacCodes.dedupe(values);
        if (grants.isEmpty()) {
            grants = List.of("authorization_code", "refresh_token");
        }
        for (String grant : grants) {
            if (!GRANT_TYPES.contains(grant)) {
                throw RbacException.badRequest("VALIDATION_FAILED", "不支持的 grant_type: " + grant);
            }
            if ("public".equals(clientType) && "client_credentials".equals(grant)) {
                throw RbacException.badRequest("VALIDATION_FAILED",
                        "public 客户端不能使用 client_credentials");
            }
        }
        return grants;
    }

    private List<String> normalizeUris(List<String> values, String field, boolean originOnly) {
        return RbacCodes.dedupe(values).stream()
                .map(value -> RbacCodes.absoluteUri(value, field, originOnly))
                .toList();
    }

    private List<String> normalizeScopes(List<String> values) {
        List<String> scopes = new ArrayList<>(RbacCodes.dedupe(values).stream()
                .map(RbacCodes::scope).toList());
        if (scopes.isEmpty()) {
            scopes.add("openid");
            scopes.add("profile");
        }
        if (!scopes.contains("openid")) {
            scopes.add(0, "openid");
        }
        return scopes;
    }

    private String normalizeAppType(String value) {
        String normalized = value == null || value.isBlank()
                ? "WEB" : value.trim().toUpperCase(Locale.ROOT);
        if (!APP_TYPES.contains(normalized)) {
            throw RbacException.badRequest("VALIDATION_FAILED",
                    "appType 仅支持 WEB / MINIPROGRAM / SERVICE / MOBILE");
        }
        return normalized;
    }

    private String normalizeClientType(String value) {
        String normalized = value == null || value.isBlank()
                ? "public" : value.trim().toLowerCase(Locale.ROOT);
        if (!CLIENT_TYPES.contains(normalized)) {
            throw RbacException.badRequest("VALIDATION_FAILED", "clientType 仅支持 public / confidential");
        }
        return normalized;
    }

    private List<String> parseJsonList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return mapper.readValue(json, new TypeReference<List<String>>() { });
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("应用配置序列化失败", ex);
        }
    }

    static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("当前运行环境不支持 SHA-256", ex);
        }
    }

    public record AppInput(String appCode, String clientId, String clientName, String description,
                           String appType, String clientType, Boolean requirePkce,
                           List<String> grantTypes, List<String> redirectUris,
                           List<String> postLogoutRedirectUris, List<String> allowedOrigins,
                           List<String> scopes, String backchannelLogoutUri) {
    }

    public record EndpointsInput(List<String> redirectUris, List<String> postLogoutRedirectUris,
                                 List<String> allowedOrigins) {
    }

    public record ScopesInput(List<String> scopes) {
    }

    public record AppView(String appCode, String clientId, String clientName, String description,
                          String appType, String clientType, boolean requirePkce, String pkceMethod,
                          List<String> grantTypes, String authMethod, String status,
                          List<String> redirectUris, List<String> postLogoutRedirectUris,
                          List<String> allowedOrigins, List<String> scopes,
                          String backchannelLogoutUri, long version, boolean hasSecret,
                          LocalDateTime createdAt, LocalDateTime updatedAt) {
    }

    public record AppPage(List<AppView> items, long total, int page, int size) {
    }

    public record CreatedApp(AppView app, String clientSecret) {
    }

    public record RotatedSecret(String clientSecret, long version) {
    }

    private record AppRow(long id, String appCode, String clientId, String appType,
                          String clientName, String description, String clientType,
                          boolean requirePkce, List<String> grantTypes,
                          String backchannelLogoutUri, long version) {
    }
}
