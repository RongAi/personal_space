package com.personalspace.sso.account;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;

/** 仅在显式开启且数据库没有完整 admin 凭据时执行一次性迁移。 */
@Component
public class AdminAccountBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminAccountBootstrap.class);

    private final JdbcAccountService accountService;
    private final boolean enabled;
    private final String username;
    private final String initialPassword;

    public AdminAccountBootstrap(JdbcAccountService accountService,
            @Value("${ps.sso.bootstrap.admin.enabled:false}") boolean enabled,
            @Value("${ps.sso.bootstrap.admin.username:admin}") String username,
            @Value("${ps.sso.bootstrap.admin.password:}") String initialPassword) {
        this.accountService = accountService;
        this.enabled = enabled;
        this.username = username;
        this.initialPassword = initialPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            return;
        }
        if (accountService.hasCompleteAdmin(username)) {
            log.info("数据库已存在完整管理员凭据，跳过初始化，登录名={}", username);
            return;
        }
        if (initialPassword == null || initialPassword.isBlank()) {
            throw new IllegalStateException("首次初始化管理员时必须提供初始密码");
        }

        try {
            accountService.createAdmin(username, initialPassword);
            log.info("管理员凭据已写入数据库，登录名={}", username);
        } catch (DuplicateKeyException ex) {
            // 并发启动时由唯一键兜底；必须重新确认完整凭据，绝不覆盖旧密码。
            if (!accountService.hasCompleteAdmin(username)) {
                throw new IllegalStateException("管理员账号已存在但凭据不完整，请先检查数据库", ex);
            }
            log.info("管理员凭据已由其他实例初始化，登录名={}", username);
        }
    }
}
