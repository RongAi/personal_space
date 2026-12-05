package com.personalspace.core;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 后端核心启动类：Spring Boot 3 资源服务器 + 模块化单体。
 * 端口 8081；OAuth2 JWT 本地验签；MyBatis-Plus 多租户行级隔离。
 */
@SpringBootApplication
@MapperScan("com.personalspace.core.**.mapper")
public class CoreApplication {

    public static void main(String[] args) {
        SpringApplication.run(CoreApplication.class, args);
    }
}
