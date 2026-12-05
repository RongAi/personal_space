package com.personalspace.restart;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 人生重启计划业务服务入口。
 *
 * <p>独立于 server-core 部署（端口 8082，仅 127.0.0.1），由 nginx 以
 * {@code /api/restart/} 前缀反向代理对外暴露，避免改动已上线的网关路由。</p>
 */
@SpringBootApplication
public class RestartApplication {

    public static void main(String[] args) {
        SpringApplication.run(RestartApplication.class, args);
    }
}
