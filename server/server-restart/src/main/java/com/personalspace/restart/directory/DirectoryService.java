package com.personalspace.restart.directory;

import com.personalspace.restart.content.Page;
import com.personalspace.restart.content.PageQuery;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class DirectoryService {

    private static final String TENANT_ID = "t_personal";

    private final JdbcTemplate jdbc;
    private final HikariDataSource ssoDataSource;

    @Autowired
    public DirectoryService(
            @Value("${restart.sso.datasource.url}") String url,
            @Value("${restart.sso.datasource.username}") String username,
            @Value("${restart.sso.datasource.password:}") String password) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setUsername(username);
        config.setPassword(password);
        config.setDriverClassName("com.mysql.cj.jdbc.Driver");
        config.setReadOnly(true);
        config.setPoolName("restart-sso-reader");
        config.setMaximumPoolSize(3);
        config.setMinimumIdle(0);
        config.setConnectionTimeout(10000);
        config.setInitializationFailTimeout(-1);
        this.ssoDataSource = new HikariDataSource(config);
        this.jdbc = new JdbcTemplate(ssoDataSource);
    }

    DirectoryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
        this.ssoDataSource = null;
    }

    public Optional<Member> findActiveMember(String subject) {        List<Member> rows = jdbc.query("""
                SELECT u.login_id, u.display_name_masked, u.status, m.role_code
                FROM membership m
                JOIN app_user u ON u.user_id = m.user_id AND u.deleted_at IS NULL
                WHERE m.tenant_id = ? AND m.sub = ? AND m.status = 'active'
                  AND m.deleted_at IS NULL AND u.status = 'active'
                """, (rs, rowNum) -> new Member(
                subject,
                rs.getString("login_id"),
                rs.getString("display_name_masked"),
                rs.getString("role_code"),
                rs.getString("status")), TENANT_ID, subject);
        return rows.stream().findFirst();
    }

    public boolean isAdmin(String subject) {
        return findActiveMember(subject).map(Member::admin).orElse(false);
    }

    /** 复用同一只读数据源，供权限解析等 sso_core 只读查询使用。 */
    public JdbcTemplate reader() {
        return jdbc;
    }

    public Page<DirectoryUser> users(PageQuery page) {
        StringBuilder where = new StringBuilder("""
                FROM membership m
                JOIN app_user u ON u.user_id = m.user_id AND u.deleted_at IS NULL
                WHERE m.tenant_id = ? AND m.deleted_at IS NULL
                """);
        List<Object> args = new ArrayList<>();
        args.add(TENANT_ID);
        if (page.q() != null) {
            where.append(" AND (u.login_id LIKE ? OR u.display_name_masked LIKE ? OR m.username LIKE ?)");
            String pattern = "%" + page.q() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) " + where, Long.class, args.toArray());
        List<Object> queryArgs = new ArrayList<>(args);
        queryArgs.add(page.size());
        queryArgs.add(page.offset());
        List<DirectoryUser> items = jdbc.query("""
                SELECT m.id, u.login_id, u.display_name_masked, u.status, m.role_code, m.joined_at
                """ + where + " ORDER BY m.joined_at DESC, m.id DESC LIMIT ? OFFSET ?",
                (rs, rowNum) -> mapUser(rs), queryArgs.toArray());
        return new Page<>(items, total == null ? 0 : total, page.page(), page.size());
    }

    public UserStats userStats() {
        return jdbc.queryForObject("""
                SELECT COUNT(*) AS total_users,
                       COALESCE(SUM(CASE WHEN m.status = 'active' AND u.status = 'active' THEN 1 ELSE 0 END), 0) AS active_users,
                       COALESCE(SUM(CASE WHEN m.role_code = 'tenant_admin' THEN 1 ELSE 0 END), 0) AS admin_users,
                       COALESCE(SUM(CASE WHEN m.role_code = 'member' THEN 1 ELSE 0 END), 0) AS member_users
                FROM membership m
                JOIN app_user u ON u.user_id = m.user_id AND u.deleted_at IS NULL
                WHERE m.tenant_id = ? AND m.deleted_at IS NULL
                """, (rs, rowNum) -> new UserStats(
                rs.getLong("total_users"),
                rs.getLong("active_users"),
                rs.getLong("admin_users"),
                rs.getLong("member_users")), TENANT_ID);
    }

    private DirectoryUser mapUser(ResultSet rs) throws SQLException {
        return new DirectoryUser(
                rs.getLong("id"),
                rs.getString("login_id"),
                rs.getString("display_name_masked"),
                rs.getString("status"),
                rs.getString("role_code"),
                rs.getObject("joined_at", LocalDateTime.class));
    }

    @PreDestroy
    void close() {
        if (ssoDataSource != null) {
            ssoDataSource.close();
        }
    }

    public record Member(String subject, String username, String displayName, String roleCode, String status) {
        public boolean admin() {
            return "tenant_admin".equals(roleCode);
        }
    }

    public record DirectoryUser(
            Long id,
            String loginId,
            String displayName,
            String status,
            String roleCode,
            LocalDateTime joinedAt
    ) {
    }

    public record UserStats(long totalUsers, long activeUsers, long adminUsers, long memberUsers) {
    }
}
