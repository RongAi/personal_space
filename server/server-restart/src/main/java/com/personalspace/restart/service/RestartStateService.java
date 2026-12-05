package com.personalspace.restart.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * 重启计划数据访问层。
 *
 * <p>所有用户数据（打卡、勾选、复盘、体检、六维评分、关键指标、月度记录、启动日）
 * 以 JSON 文档整体持久化于 {@code rb_user_state}；六维基线/12 月目标等配置持久化于
 * {@code rb_config}，首次访问自动写入默认值。</p>
 */
@Service
public class RestartStateService {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 六维基线 / 12 月目标（配置数据，落 rb_config 后可运维调整） */
    private static final String DEFAULT_SCORING = """
            {
              "target": {"energy": 75, "mind": 75, "exec": 80, "conf": 75, "skill": 80, "social": 70},
              "base":   {"energy": 35, "mind": 30, "exec": 25, "conf": 30, "skill": 45, "social": 25}
            }
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public RestartStateService(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    public record Stored(JsonNode state, JsonNode scoring, String updatedAt) {
    }

    /** 数据库连通性探测（部署前后都调用一次，确保链路真的通）。 */
    public void ping() {
        Integer one = jdbc.queryForObject("SELECT 1", Integer.class);
        if (one == null || one != 1) {
            throw new IllegalStateException("数据库连通性探测返回异常");
        }
    }

    public JsonNode loadScoring() {
        List<String> rows = jdbc.queryForList("SELECT v FROM rb_config WHERE k = 'scoring'", String.class);
        if (rows.isEmpty()) {
            jdbc.update("INSERT INTO rb_config(k, v) VALUES('scoring', ?) "
                    + "ON DUPLICATE KEY UPDATE v = VALUES(v)", DEFAULT_SCORING);
            return readJson(DEFAULT_SCORING);
        }
        JsonNode node = readJson(rows.get(0));
        return node == null ? readJson(DEFAULT_SCORING) : node;
    }

    public Stored load(String subject, String username) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT payload, DATE_FORMAT(updated_at, '%Y-%m-%d %H:%i:%s') AS ts "
                        + "FROM rb_user_state WHERE subject = ?", subject);
        if (rows.isEmpty()) {
            JsonNode fresh = defaultState(loadScoring());
            save(subject, username, fresh);
            return new Stored(fresh, loadScoring(), now());
        }
        Object payload = rows.get(0).get("payload");
        JsonNode parsed = payload == null ? null : readJson(String.valueOf(payload));
        if (parsed == null || !parsed.isObject()) {
            parsed = defaultState(loadScoring());
        }
        Object ts = rows.get(0).get("ts");
        return new Stored(parsed, loadScoring(), ts == null ? now() : String.valueOf(ts));
    }

    public Stored save(String subject, String username, JsonNode state) {
        jdbc.update("INSERT INTO rb_user_state(subject, username, payload) VALUES(?, ?, ?) "
                        + "ON DUPLICATE KEY UPDATE username = VALUES(username), payload = VALUES(payload), "
                        + "updated_at = CURRENT_TIMESTAMP",
                subject, username, state.toString());
        return new Stored(state, loadScoring(), now());
    }

    public Stored reset(String subject, String username) {
        jdbc.update("DELETE FROM rb_user_state WHERE subject = ?", subject);
        return load(subject, username);
    }

    public String now() {
        return LocalDateTime.now(ZONE).format(TS);
    }

    private JsonNode defaultState(JsonNode scoring) {
        ObjectNode root = mapper.createObjectNode();
        root.put("startDate", LocalDate.now(ZONE).toString());
        root.set("heat", mapper.createObjectNode());
        root.set("checks", mapper.createObjectNode());
        root.set("notes", mapper.createObjectNode());
        root.set("exam", mapper.createObjectNode());
        JsonNode base = scoring.path("base");
        root.set("scores", base.isObject() ? base.deepCopy() : mapper.createObjectNode());
        ObjectNode metrics = root.putObject("metrics");
        metrics.put("weight", 65);
        metrics.put("phone", 5.5);
        metrics.put("books", 0);
        metrics.put("trips", 0);
        metrics.put("outputs", 0);
        metrics.put("sleep", 0);
        ObjectNode monthly = root.putObject("monthly");
        ObjectNode m0 = monthly.putObject("0");
        m0.put("score", 32);
        m0.put("weight", 65);
        return root;
    }

    private JsonNode readJson(String raw) {
        try {
            return mapper.readTree(raw);
        } catch (Exception ex) {
            return null;
        }
    }
}
