package com.personalspace.llm.channel;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * 渠道与模型目录的 JDBC 仓储（应用账号无 DDL 权限）。
 */
@Repository
public class ChannelRepository {

    private static final String COLUMNS = """
            id, channel_uid, provider_code, name, base_url, api_key_cipher, api_key_hint,
            api_key_fingerprint, api_key_updated_at, default_model, timeout_ms, max_retries,
            enabled, is_default, extra_json, last_test_ok, last_test_latency_ms, last_test_at,
            version, created_by, updated_by, created_at, updated_at
            """;

    private static final RowMapper<ChannelRow> CHANNEL_MAPPER = (rs, rowNum) -> new ChannelRow(
            rs.getLong("id"),
            rs.getString("channel_uid"),
            rs.getString("provider_code"),
            rs.getString("name"),
            rs.getString("base_url"),
            rs.getString("api_key_cipher"),
            rs.getString("api_key_hint"),
            rs.getString("api_key_fingerprint"),
            rs.getObject("api_key_updated_at", LocalDateTime.class),
            rs.getString("default_model"),
            rs.getInt("timeout_ms"),
            rs.getInt("max_retries"),
            rs.getBoolean("enabled"),
            rs.getBoolean("is_default"),
            rs.getString("extra_json"),
            rs.getObject("last_test_ok") == null ? null : rs.getInt("last_test_ok") != 0,
            rs.getObject("last_test_latency_ms", Integer.class),
            rs.getObject("last_test_at", LocalDateTime.class),
            rs.getLong("version"),
            rs.getString("created_by"),
            rs.getString("updated_by"),
            rs.getObject("created_at", LocalDateTime.class),
            rs.getObject("updated_at", LocalDateTime.class));

    private static final RowMapper<ChannelModel> MODEL_MAPPER = (rs, rowNum) -> new ChannelModel(
            rs.getLong("id"),
            rs.getLong("channel_id"),
            rs.getString("model_code"),
            rs.getString("label"),
            splitCapabilities(rs.getString("capabilities")),
            rs.getBoolean("enabled"),
            rs.getBoolean("is_default"),
            rs.getInt("sort_no"));

    private final JdbcTemplate jdbc;

    public ChannelRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ChannelRow> findAll() {
        return jdbc.query("SELECT " + COLUMNS + " FROM llm_channel ORDER BY is_default DESC, id ASC", CHANNEL_MAPPER);
    }

    public Optional<ChannelRow> findById(long id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM llm_channel WHERE id = ?", CHANNEL_MAPPER, id)
                .stream().findFirst();
    }

    public Optional<ChannelRow> findDefault() {
        return jdbc.query("SELECT " + COLUMNS
                        + " FROM llm_channel WHERE enabled = 1 AND is_default = 1 ORDER BY id ASC LIMIT 1",
                CHANNEL_MAPPER).stream().findFirst();
    }

    public Optional<ChannelRow> findFirstEnabled() {
        return jdbc.query("SELECT " + COLUMNS
                        + " FROM llm_channel WHERE enabled = 1 ORDER BY is_default DESC, id ASC LIMIT 1",
                CHANNEL_MAPPER).stream().findFirst();
    }

    public Optional<ChannelRow> findByName(String name) {
        return jdbc.query("SELECT " + COLUMNS + " FROM llm_channel WHERE name = ?", CHANNEL_MAPPER, name)
                .stream().findFirst();
    }

    public long insert(ChannelRow row) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO llm_channel
                        (channel_uid, provider_code, name, base_url, api_key_cipher, api_key_hint,
                         api_key_fingerprint, api_key_updated_at, default_model, timeout_ms, max_retries,
                         enabled, is_default, extra_json, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, PreparedStatement.RETURN_GENERATED_KEYS);
            int index = 1;
            ps.setString(index++, row.channelUid());
            ps.setString(index++, row.providerCode());
            ps.setString(index++, row.name());
            ps.setString(index++, row.baseUrl());
            ps.setString(index++, row.apiKeyCipher());
            ps.setString(index++, row.apiKeyHint());
            ps.setString(index++, row.apiKeyFingerprint());
            setTimestamp(ps, index++, row.apiKeyUpdatedAt());
            ps.setString(index++, row.defaultModel());
            ps.setInt(index++, row.timeoutMs());
            ps.setInt(index++, row.maxRetries());
            ps.setBoolean(index++, row.enabled());
            ps.setBoolean(index++, row.isDefault());
            setString(ps, index++, row.extraJson());
            ps.setString(index++, row.createdBy());
            ps.setString(index, row.updatedBy());
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("渠道创建失败：未获取自增主键");
        }
        return key.longValue();
    }

    public void update(ChannelRow row) {
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    UPDATE llm_channel
                    SET provider_code = ?, name = ?, base_url = ?, api_key_cipher = ?, api_key_hint = ?,
                        api_key_fingerprint = ?, api_key_updated_at = ?, default_model = ?,
                        timeout_ms = ?, max_retries = ?, enabled = ?, is_default = ?, extra_json = ?,
                        last_test_ok = ?, last_test_latency_ms = ?, last_test_at = ?,
                        version = version + 1, updated_by = ?, updated_at = CURRENT_TIMESTAMP(3)
                    WHERE id = ?
                    """);
            int index = 1;
            ps.setString(index++, row.providerCode());
            ps.setString(index++, row.name());
            ps.setString(index++, row.baseUrl());
            ps.setString(index++, row.apiKeyCipher());
            ps.setString(index++, row.apiKeyHint());
            ps.setString(index++, row.apiKeyFingerprint());
            setTimestamp(ps, index++, row.apiKeyUpdatedAt());
            ps.setString(index++, row.defaultModel());
            ps.setInt(index++, row.timeoutMs());
            ps.setInt(index++, row.maxRetries());
            ps.setBoolean(index++, row.enabled());
            ps.setBoolean(index++, row.isDefault());
            setString(ps, index++, row.extraJson());
            setBoolean(ps, index++, row.lastTestOk());
            setInteger(ps, index++, row.lastTestLatencyMs());
            setTimestamp(ps, index++, row.lastTestAt());
            ps.setString(index++, row.updatedBy());
            ps.setLong(index, row.id());
            return ps;
        });
    }

    public void disable(long id, String updatedBy) {
        jdbc.update("""
                UPDATE llm_channel SET enabled = 0, version = version + 1, updated_by = ?,
                       updated_at = CURRENT_TIMESTAMP(3)
                WHERE id = ?
                """, updatedBy, id);
    }

    public void clearDefault() {
        jdbc.update("UPDATE llm_channel SET is_default = 0 WHERE is_default = 1");
    }

    public void resetAsDefault(long id) {
        jdbc.update("UPDATE llm_channel SET is_default = 1, version = version + 1 WHERE id = ?", id);
    }

    public void delete(long id) {
        jdbc.update("DELETE FROM llm_channel WHERE id = ?", id);
    }

    public void updateLastTest(long id, boolean ok, Integer latencyMs) {
        jdbc.update("""
                UPDATE llm_channel SET last_test_ok = ?, last_test_latency_ms = ?,
                       last_test_at = CURRENT_TIMESTAMP(3)
                WHERE id = ?
                """, ok ? 1 : 0, latencyMs, id);
    }

    public long count() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM llm_channel", Long.class);
        return count == null ? 0 : count;
    }

    public List<ChannelModel> findModels(long channelId) {
        return jdbc.query("""
                SELECT id, channel_id, model_code, label, capabilities, enabled, is_default, sort_no
                FROM llm_channel_model
                WHERE channel_id = ?
                ORDER BY sort_no ASC, id ASC
                """, MODEL_MAPPER, channelId);
    }

    public void replaceModels(long channelId, List<ChannelModel> models) {
        jdbc.update("DELETE FROM llm_channel_model WHERE channel_id = ?", channelId);
        for (ChannelModel model : models) {
            jdbc.update("""
                    INSERT INTO llm_channel_model
                        (channel_id, model_code, label, capabilities, enabled, is_default, sort_no)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, channelId, model.code(), model.label(), String.join(",", model.capabilities()),
                    model.enabled(), model.isDefault(), model.sortNo());
        }
    }

    private static List<String> splitCapabilities(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    private static void setString(PreparedStatement ps, int index, String value) throws java.sql.SQLException {
        if (value == null) {
            ps.setNull(index, Types.VARCHAR);
        } else {
            ps.setString(index, value);
        }
    }

    private static void setInteger(PreparedStatement ps, int index, Integer value) throws java.sql.SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }

    private static void setBoolean(PreparedStatement ps, int index, Boolean value) throws java.sql.SQLException {
        if (value == null) {
            ps.setNull(index, Types.BOOLEAN);
        } else {
            ps.setBoolean(index, value);
        }
    }

    private static void setTimestamp(PreparedStatement ps, int index, LocalDateTime value) throws java.sql.SQLException {
        if (value == null) {
            ps.setNull(index, Types.TIMESTAMP);
        } else {
            ps.setObject(index, value);
        }
    }
}
