package com.personalspace.llm;

import com.personalspace.llm.config.LlmProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * 大模型接入服务入口。
 *
 * <p>独立于网关部署（端口 8083，仅 127.0.0.1），由 Nginx 以 {@code /api/llm/}
 * 前缀反向代理对外暴露，密钥只在服务内部解密使用，绝不下发前端。</p>
 */
@SpringBootApplication
@EnableConfigurationProperties(LlmProperties.class)
public class LlmApplication {

    public static void main(String[] args) {
        SpringApplication.run(LlmApplication.class, args);
    }
}
