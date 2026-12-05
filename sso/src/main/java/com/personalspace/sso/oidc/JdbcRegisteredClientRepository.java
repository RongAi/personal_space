package com.personalspace.sso.oidc;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;

import java.time.Duration;
import java.util.List;

/**
 * 基于 {@code sso_core.oidc_client} 的 RegisteredClient 仓库。
 *
 * <p>表结构不是 Spring Authorization Server 自带的 {@code oauth2_registered_client}，
 * 因此不使用 {@code JdbcRegisteredClientRepository}，而是按本系统数据模型读取：</p>
 * <ul>
 *   <li>{@code oidc_client} 基本信息与 confidential 密钥哈希；</li>
 *   <li>{@code oidc_client_endpoint} 精确回调白名单；</li>
 *   <li>{@code oidc_client_scope} scope 白名单。</li>
 * </ul>
 *
 * <p>{@code id} 采用 {@code tenantId:clientId} 的稳定格式，重启后不变，
 * 便于 SAS 通过 {@link #findById(String)} 还原客户端。数据库不可用或客户端未登记时，
 * 可降级到内存仓库（由特性开关控制，默认关闭 JDBC）。</p>
 */
public class JdbcRegisteredClientRepository implements RegisteredClientRepository {

    private static final Logger log = LoggerFactory.getLogger(JdbcRegisteredClientRepository.class);

    private static final String CLIENT_SQL = """
            SELECT id, tenant_id, client_id, client_name, client_type, require_pkce,
                   grant_types, auth_method, backchannel_logout_uri,
                   client_secret_hash
            FROM oidc_client
            WHERE client_id = ? AND status = 'active' AND deleted_at IS NULL
            ORDER BY id
            """;

    private static final String CLIENT_BY_ID_SQL = """
            SELECT id, tenant_id, client_id, client_name, client_type, require_pkce,
                   grant_types, auth_method, backchannel_logout_uri,
                   client_secret_hash
            FROM oidc_client
            WHERE tenant_id = ? AND client_id = ? AND status = 'active' AND deleted_at IS NULL
            """;

    private static final String ENDPOINT_SQL = """
            SELECT uri_type, uri_value
            FROM oidc_client_endpoint
            WHERE tenant_id = ? AND client_id = ?
            ORDER BY id
            """;

    private static final String SCOPE_SQL = """
            SELECT scope
            FROM oidc_client_scope
            WHERE tenant_id = ? AND client_id = ?
            ORDER BY id
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final RegisteredClientRepository fallback;

    public JdbcRegisteredClientRepository(JdbcTemplate jdbc, ObjectMapper mapper,
                                          RegisteredClientRepository fallback) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.fallback = fallback;
    }

    @Override
    public void save(RegisteredClient registeredClient) {
        throw new UnsupportedOperationException("接入应用请通过 SSO 内部管理 API 维护");
    }

    @Override
    public RegisteredClient findById(String id) {
        int separator = id == null ? -1 : id.indexOf(':');
        if (separator <= 0 || separator == id.length() - 1) {
            return fallback == null ? null : fallback.findById(id);
        }
        String tenantId = id.substring(0, separator);
        String clientId = id.substring(separator + 1);
        try {
            List<ClientRow> rows = jdbc.query(CLIENT_BY_ID_SQL,
                    (rs, rowNum) -> mapRow(rs), tenantId, clientId);
            return rows.isEmpty() ? null : build(rows.get(0));
        } catch (DataAccessException ex) {
            return fallbackById(id, ex);
        }
    }

    @Override
    public RegisteredClient findByClientId(String clientId) {
        try {
            List<ClientRow> rows = jdbc.query(CLIENT_SQL, (rs, rowNum) -> mapRow(rs), clientId);
            if (rows.isEmpty()) {
                return fallback == null ? null : fallback.findByClientId(clientId);
            }
            if (rows.size() > 1) {
                log.warn("client_id={} 在多个租户重复登记，使用 id 最小的记录", clientId);
            }
            return build(rows.get(0));
        } catch (DataAccessException ex) {
            log.warn("读取 oidc_client 失败，降级到内存客户端仓库: {}", ex.getMessage());
            return fallback == null ? null : fallback.findByClientId(clientId);
        }
    }

    private RegisteredClient fallbackById(String id, DataAccessException ex) {
        log.warn("读取 oidc_client 失败，降级到内存客户端仓库: {}", ex.getMessage());
        return fallback == null ? null : fallback.findById(id);
    }

    private RegisteredClient build(ClientRow row) {
        List<String> redirectUris;
        List<String> postLogoutUris;
        List<String> scopes;
        try {
            var endpoints = jdbc.query(ENDPOINT_SQL,
                    (rs, rowNum) -> new EndpointRow(rs.getString("uri_type"), rs.getString("uri_value")),
                    row.tenantId(), row.clientId());
            redirectUris = endpoints.stream()
                    .filter(e -> "redirect".equals(e.type())).map(EndpointRow::value).toList();
            postLogoutUris = endpoints.stream()
                    .filter(e -> "post_logout".equals(e.type())).map(EndpointRow::value).toList();
            scopes = jdbc.queryForList(SCOPE_SQL, String.class, row.tenantId(), row.clientId());
        } catch (DataAccessException ex) {
            log.warn("读取 client_id={} 的端点或 scope 失败: {}", row.clientId(), ex.getMessage());
            return null;
        }

        if (redirectUris.isEmpty()) {
            log.warn("client_id={} 未配置 redirect 白名单，拒绝加载", row.clientId());
            return null;
        }
        if (scopes.isEmpty()) {
            log.warn("client_id={} 未配置 scope，默认使用 openid/profile", row.clientId());
            scopes = List.of("openid", "profile");
        }

        boolean confidential = "confidential".equalsIgnoreCase(row.clientType());
        String secretHash = row.secretHash();
        if (confidential && (secretHash == null || secretHash.isBlank())) {
            log.warn("client_id={} 为 confidential 但未配置密钥哈希，拒绝加载", row.clientId());
            return null;
        }

        RegisteredClient.Builder builder = RegisteredClient
                .withId(row.tenantId() + ":" + row.clientId())
                .clientId(row.clientId())
                .clientName(row.clientName());

        if (confidential) {
            builder.clientSecret(secretHash)
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST);
        } else {
            builder.clientAuthenticationMethod(ClientAuthenticationMethod.NONE);
        }

        for (String grantType : parseGrants(row.grantTypes())) {
            AuthorizationGrantType resolved = resolveGrant(grantType);
            if (resolved != null) {
                builder.authorizationGrantType(resolved);
            }
        }

        redirectUris.forEach(builder::redirectUri);
        postLogoutUris.forEach(builder::postLogoutRedirectUri);
        scopes.forEach(builder::scope);

        return builder
                .clientSettings(ClientSettings.builder()
                        .requireProofKey(row.requirePkce())
                        .requireAuthorizationConsent(false)
                        .build())
                .tokenSettings(TokenSettings.builder()
                        .accessTokenTimeToLive(Duration.ofMinutes(15))
                        .refreshTokenTimeToLive(Duration.ofDays(7))
                        .build())
                .build();
    }

    private List<String> parseGrants(String json) {
        if (json == null || json.isBlank()) {
            return List.of(AuthorizationGrantType.AUTHORIZATION_CODE.getValue(),
                    AuthorizationGrantType.REFRESH_TOKEN.getValue());
        }
        try {
            List<String> values = mapper.readValue(json, new TypeReference<List<String>>() { });
            return values.isEmpty()
                    ? List.of(AuthorizationGrantType.AUTHORIZATION_CODE.getValue())
                    : values;
        } catch (Exception ex) {
            log.warn("grant_types 不是合法 JSON 数组，使用授权码 + 刷新令牌: {}", json);
            return List.of(AuthorizationGrantType.AUTHORIZATION_CODE.getValue(),
                    AuthorizationGrantType.REFRESH_TOKEN.getValue());
        }
    }

    private static AuthorizationGrantType resolveGrant(String value) {
        if (AuthorizationGrantType.AUTHORIZATION_CODE.getValue().equals(value)) {
            return AuthorizationGrantType.AUTHORIZATION_CODE;
        }
        if (AuthorizationGrantType.REFRESH_TOKEN.getValue().equals(value)) {
            return AuthorizationGrantType.REFRESH_TOKEN;
        }
        if (AuthorizationGrantType.CLIENT_CREDENTIALS.getValue().equals(value)) {
            return AuthorizationGrantType.CLIENT_CREDENTIALS;
        }
        log.warn("忽略不支持的 grant_type: {}", value);
        return null;
    }

    private static ClientRow mapRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new ClientRow(
                rs.getString("tenant_id"),
                rs.getString("client_id"),
                rs.getString("client_name"),
                rs.getString("client_type"),
                rs.getBoolean("require_pkce"),
                rs.getString("grant_types"),
                rs.getString("backchannel_logout_uri"),
                rs.getString("client_secret_hash"));
    }

    private record ClientRow(String tenantId, String clientId, String clientName,
                             String clientType, boolean requirePkce, String grantTypes,
                             String backchannelLogoutUri, String secretHash) {
    }

    private record EndpointRow(String type, String value) {
    }
}
