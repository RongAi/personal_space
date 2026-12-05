package com.personalspace.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Spring Cloud Gateway 4.x 启动类（reactive 栈）。
 * 端口 8080，路由 /api/v1/** → server-core(8081)，/oauth2/** 等 → sso(9000)。
 */
@SpringBootApplication
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
