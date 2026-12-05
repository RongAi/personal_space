package com.personalspace.llm.directory;

import com.personalspace.llm.config.LlmProperties;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PreDestroy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/**
 * 管理员身份校验：以只读连接查询 {@code sso_core} 的成员关系，按 JWT subject 判断 tenant_admin。
 *
 * <p>与 server-restart 的目录校验保持一致，仅取最小字段，不读取任何 PII 明文。</p>
 */
@Service
public class DirectoryService {

    private static final String TENANT_ID = "t_personal";

    private final JdbcTemplate jdbc;
    private final HikariDataSource ssoDataSource;

    public DirectoryService(LlmProperties properties) {
        LlmProperties.Datasource config = properties.getSso().getDatasource();
        HikariConfig hikari = new HikariConfig();
        hikari.setJdbcUrl(config.getUrl());
        hikari.setUsername(config.getUsername());
        hikari.setPassword(config.getPassword());
        hikari.setDriverClassName("com.mysql.cj.jdbc.Driver");
        hikari.setReadOnly(true);
        hikari.setPoolName("llm-sso-reader");
        hikari.setMaximumPoolSize(3);
        hikari.setMinimumIdle(0);
        hikari.setConnectionTimeout(10000);
        hikari.setInitializationFailTimeout(-1);
        this.ssoDataSource = new HikariDataSource(hikari);
        this.jdbc = new JdbcTemplate(ssoDataSource);
    }

    public boolean isAdmin(String subject) {
        if (subject == null || subject.isBlank()) {
            return false;
        }
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM membership m
                JOIN app_user u ON u.user_id = m.user_id AND u.deleted_at IS NULL
                WHERE m.tenant_id = ? AND m.sub = ? AND m.status = 'active'
                  AND m.deleted_at IS NULL AND u.status = 'active' AND m.role_code = 'tenant_admin'
                """, Integer.class, TENANT_ID, subject);
        return count != null && count > 0;
    }

    @PreDestroy
    void close() {
        ssoDataSource.close();
    }
}
