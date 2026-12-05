package com.personalspace.sso;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 统一认证中心启动类。
 *
 * <p>基于 Spring Boot 3.3.6 + Spring Authorization Server 的 OIDC Provider 骨架。
 * 冻结技术栈：Java 17、Spring Security 6、Redis（可降级）。</p>
 */
@SpringBootApplication
public class SsoApplication {

    public static void main(String[] args) {
        SpringApplication.run(SsoApplication.class, args);
    }
}
