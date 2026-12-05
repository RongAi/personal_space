package com.personalspace.restart.repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.restart.content.Content;
import com.personalspace.restart.content.ContentEvent;
import com.personalspace.restart.content.ContentInput;
import com.personalspace.restart.content.ContentStatus;
import com.personalspace.restart.content.ContentType;
import com.personalspace.restart.content.Page;
import com.personalspace.restart.content.PageQuery;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class ContentRepository {

    private static final String COLUMNS = """
            id, type, title, summary, body, extra_json, owner_subject, owner_username,
            status, reject_reason, reviewer_subject, reviewed_at, published_at,
            version, created_at, updated_at
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public ContentRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public Optional<Content> findOwned(long id, String ownerSubject) {
        return findOne("SELECT " + COLUMNS + " FROM rb_content "
                + "WHERE id = ? AND owner_subject = ? AND deleted_at IS NULL", id, ownerSubject);
    }

    public Optional<Content> findAdminVisible(long id, String adminSubject) {
        return findOne("SELECT " + COLUMNS + " FROM rb_content "
                + "WHERE id = ? AND deleted_at IS NULL "
                + "AND (owner_subject = ? OR status <> 'DRAFT')", id, adminSubject);
    }

    public Page<Content> listPublished(ContentType type, PageQuery page) {
        return search("deleted_at IS NULL AND status = 'PUBLISHED'",
                new ArrayList<>(), type, null, page);
    }

    public Page<Content> listMine(String ownerSubject, ContentType type, ContentStatus status, PageQuery page) {
        List<Object> args = new ArrayList<>();
        args.add(ownerSubject);
        return search("deleted_at IS NULL AND owner_subject = ?", args, type, status, page);
    }

    public Page<Content> listAdmin(String adminSubject, ContentType type, ContentStatus status, PageQuery page) {
        List<Object> args = new ArrayList<>();
        args.add(adminSubject);
        return search("deleted_at IS NULL AND (owner_subject = ? OR status <> 'DRAFT')",
                args, type, status, page);
    }

    private Page<Content> search(String baseWhere, List<Object> args, ContentType type,
                                 ContentStatus status, PageQuery page) {
        StringBuilder where = new StringBuilder(baseWhere);
        if (type != null) {
            where.append(" AND type = ?");
            args.add(type.name());
        }
        if (status != null) {
            where.append(" AND status = ?");
            args.add(status.name());
        }
        if (page.q() != null) {
            where.append(" AND (title LIKE ? OR summary LIKE ? OR body LIKE ?)");
            String pattern = "%" + page.q() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM rb_content WHERE " + where,
                Long.class, args.toArray());
        List<Object> queryArgs = new ArrayList<>(args);
        queryArgs.add(page.size());
        queryArgs.add(page.offset());
        List<Content> items = jdbc.query("SELECT " + COLUMNS + " FROM rb_content WHERE " + where
                        + " ORDER BY updated_at DESC, id DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> mapContent(rs), queryArgs.toArray());
        return new Page<>(items, total == null ? 0 : total, page.page(), page.size());
    }

    public long create(ContentInput input, String ownerSubject, String ownerUsername) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement("""
                    INSERT INTO rb_content(
                        type, title, summary, body, extra_json,
                        owner_subject, owner_username, status, version)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', 1)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, input.type().name());
            ps.setString(2, input.title());
            ps.setString(3, input.summary());
            ps.setString(4, input.body());
            ps.setString(5, json(input.extra()));
            ps.setString(6, ownerSubject);
            ps.setString(7, ownerUsername);
            return ps;
        }, keys);
        Number key = keys.getKey();
        if (key == null) {
            throw new IllegalStateException("内容创建后未返回主键");
        }
        return key.longValue();
    }

    public int update(Content current, ContentInput input, boolean admin) {
        List<Object> args = new ArrayList<>();
        args.add(input.type().name());
        args.add(input.title());
        args.add(input.summary());
        args.add(input.body());
        args.add(json(input.extra()));
        String sql = """
                UPDATE rb_content
                SET type = ?, title = ?, summary = ?, body = ?, extra_json = ?,
                    version = version + 1, updated_at = CURRENT_TIMESTAMP(3)
                WHERE id = ? AND version = ? AND status = ? AND deleted_at IS NULL
                  AND status IN ('DRAFT', 'REJECTED') AND
                """;
        args.add(current.id());
        args.add(current.version());
        args.add(current.status().name());
        if (admin) {
            sql += " (owner_subject = ? OR status <> 'DRAFT')";
        } else {
            sql += " owner_subject = ?";
        }
        args.add(current.ownerSubject());
        return jdbc.update(sql, args.toArray());
    }

    public int softDelete(Content current, boolean admin) {
        String sql = """
                UPDATE rb_content
                SET deleted_at = CURRENT_TIMESTAMP(3), version = version + 1,
                    updated_at = CURRENT_TIMESTAMP(3)
                WHERE id = ? AND version = ? AND status = ? AND deleted_at IS NULL
                  AND status IN ('DRAFT', 'REJECTED') AND
                """;
        List<Object> args = new ArrayList<>();
        args.add(current.id());
        args.add(current.version());
        args.add(current.status().name());
        if (admin) {
            sql += " (owner_subject = ? OR status <> 'DRAFT')";
        } else {
            sql += " owner_subject = ?";
        }
        args.add(current.ownerSubject());
        return jdbc.update(sql, args.toArray());
    }

    public int transition(Content current, WorkflowUpdate update, boolean admin) {
        StringBuilder sql = new StringBuilder("UPDATE rb_content SET status = ?");
        List<Object> args = new ArrayList<>();
        args.add(update.target().name());
        if (update.reviewMode() == ReviewMode.CLEAR) {
            sql.append(", reject_reason = NULL, reviewer_subject = NULL, reviewed_at = NULL");
        } else if (update.reviewMode() == ReviewMode.STAMP) {
            sql.append(", reject_reason = ?, reviewer_subject = ?, reviewed_at = CURRENT_TIMESTAMP(3)");
            args.add(update.rejectReason());
            args.add(update.reviewerSubject());
        }
        if (update.stampPublished()) {
            sql.append(", published_at = CURRENT_TIMESTAMP(3)");
        }
        sql.append("""
                , version = version + 1, updated_at = CURRENT_TIMESTAMP(3)
                WHERE id = ? AND version = ? AND status = ? AND deleted_at IS NULL AND
                """);
        args.add(current.id());
        args.add(current.version());
        args.add(current.status().name());
        if (admin) {
            sql.append(" (owner_subject = ? OR status <> 'DRAFT')");
        } else {
            sql.append(" owner_subject = ?");
        }
        args.add(current.ownerSubject());
        return jdbc.update(sql.toString(), args.toArray());
    }

    public void appendEvent(long contentId, String eventType, String actorSubject,
                            ContentStatus fromStatus, ContentStatus toStatus, String note) {
        jdbc.update("""
                INSERT INTO rb_content_event(
                    content_id, event_type, actor_subject, from_status, to_status, note)
                VALUES (?, ?, ?, ?, ?, ?)
                """, contentId, eventType, actorSubject,
                fromStatus == null ? null : fromStatus.name(),
                toStatus == null ? null : toStatus.name(), note);
    }

    public List<ContentEvent> events(long contentId) {
        return jdbc.query("""
                SELECT id, content_id, event_type, actor_subject, from_status, to_status, note, created_at
                FROM rb_content_event
                WHERE content_id = ?
                ORDER BY created_at ASC, id ASC
                """, (rs, rowNum) -> new ContentEvent(
                rs.getLong("id"),
                rs.getLong("content_id"),
                rs.getString("event_type"),
                rs.getString("actor_subject"),
                enumValue(rs.getString("from_status"), ContentStatus.class),
                enumValue(rs.getString("to_status"), ContentStatus.class),
                rs.getString("note"),
                time(rs, "created_at")), contentId);
    }

    public ContentCounts adminCounts(String adminSubject) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(CASE WHEN status = 'PENDING' THEN 1 ELSE 0 END), 0) AS pending_count,
                       COALESCE(SUM(CASE WHEN status = 'PUBLISHED' THEN 1 ELSE 0 END), 0) AS published_count,
                       COALESCE(SUM(CASE WHEN type = 'BOOK' THEN 1 ELSE 0 END), 0) AS book_count,
                       COALESCE(SUM(CASE WHEN type = 'JOURNAL' THEN 1 ELSE 0 END), 0) AS journal_count,
                       COALESCE(SUM(CASE WHEN type = 'QUOTE' THEN 1 ELSE 0 END), 0) AS quote_count,
                       COALESCE(SUM(CASE WHEN type = 'PLAN_TEMPLATE' THEN 1 ELSE 0 END), 0) AS plan_template_count
                FROM rb_content
                WHERE deleted_at IS NULL AND (owner_subject = ? OR status <> 'DRAFT')
                """, (rs, rowNum) -> {
            Map<ContentType, Long> counts = new EnumMap<>(ContentType.class);
            counts.put(ContentType.BOOK, rs.getLong("book_count"));
            counts.put(ContentType.JOURNAL, rs.getLong("journal_count"));
            counts.put(ContentType.QUOTE, rs.getLong("quote_count"));
            counts.put(ContentType.PLAN_TEMPLATE, rs.getLong("plan_template_count"));
            return new ContentCounts(rs.getLong("pending_count"), rs.getLong("published_count"), counts);
        }, adminSubject);
    }

    public long todayEventCount(String adminSubject) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM rb_content_event e
                JOIN rb_content c ON c.id = e.content_id
                WHERE c.deleted_at IS NULL AND (c.owner_subject = ? OR c.status <> 'DRAFT')
                  AND e.created_at >= CURRENT_DATE
                  AND e.created_at < DATE_ADD(CURRENT_DATE, INTERVAL 1 DAY)
                """, Long.class, adminSubject);
        return count == null ? 0 : count;
    }

    private Optional<Content> findOne(String sql, Object... args) {
        List<Content> rows = jdbc.query(sql, (rs, rowNum) -> mapContent(rs), args);
        return rows.stream().findFirst();
    }

    private Content mapContent(ResultSet rs) throws SQLException {
        return new Content(
                rs.getLong("id"),
                ContentType.valueOf(rs.getString("type")),
                rs.getString("title"),
                rs.getString("summary"),
                rs.getString("body"),
                extra(rs),
                rs.getString("owner_subject"),
                rs.getString("owner_username"),
                ContentStatus.valueOf(rs.getString("status")),
                rs.getString("reject_reason"),
                rs.getString("reviewer_subject"),
                time(rs, "reviewed_at"),
                time(rs, "published_at"),
                rs.getLong("version"),
                time(rs, "created_at"),
                time(rs, "updated_at"));
    }

    private JsonNode extra(ResultSet rs) throws SQLException {
        String raw = rs.getString("extra_json");
        if (raw == null) {
            return null;
        }
        try {
            return mapper.readTree(raw);
        } catch (JsonProcessingException ex) {
            throw new SQLException("内容扩展字段不是有效 JSON", ex);
        }
    }

    private String json(JsonNode node) {
        return node == null ? null : node.toString();
    }

    private LocalDateTime time(ResultSet rs, String column) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(column);
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private <E extends Enum<E>> E enumValue(String value, Class<E> type) {
        return value == null ? null : Enum.valueOf(type, value);
    }

    public enum ReviewMode {
        PRESERVE,
        CLEAR,
        STAMP
    }

    public record WorkflowUpdate(
            ContentStatus target,
            String rejectReason,
            String reviewerSubject,
            ReviewMode reviewMode,
            boolean stampPublished
    ) {
    }

    public record ContentCounts(
            long pendingCount,
            long publishedCount,
            Map<ContentType, Long> contentCounts
    ) {
    }
}
