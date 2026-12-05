package com.personalspace.sso.rbac;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 权限版本号：任何授权变更在同一事务内 +1，供读取方失效缓存。 */
@Service
public class RbacVersionService {

    private static final String TENANT_ID = "t_personal";

    private final JdbcTemplate jdbc;

    public RbacVersionService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public long bump() {
        int updated = jdbc.update(
                "UPDATE rbac_version SET version = version + 1 WHERE tenant_id = ?", TENANT_ID);
        if (updated == 0) {
            jdbc.update("INSERT INTO rbac_version (tenant_id, version) VALUES (?, 1)", TENANT_ID);
        }
        return current();
    }

    public long current() {
        Long version = jdbc.query("SELECT version FROM rbac_version WHERE tenant_id = ?",
                rs -> rs.next() ? rs.getLong(1) : null, TENANT_ID);
        return version == null ? 1L : version;
    }
}
