package com.personalspace.llm.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 上游 HTTP 客户端与流式任务执行器。
 *
 * <p>使用 JDK 17 原生 HttpClient，不引入 WebFlux；SSE 读取放到独立线程池，避免占用请求线程。</p>
 */
@Configuration
public class HttpClientConfig {

    @Bean
    public HttpClient llmHttpClient(LlmProperties properties) {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(properties.getHttp().getConnectTimeoutMs()))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Bean(name = "llmStreamExecutor")
    public ThreadPoolTaskExecutor llmStreamExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(8);
        executor.setMaxPoolSize(32);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("llm-stream-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }

    @Bean(name = "llmHeartbeatScheduler", destroyMethod = "shutdown")
    public ScheduledExecutorService llmHeartbeatScheduler() {
        AtomicInteger seq = new AtomicInteger();
        return Executors.newScheduledThreadPool(1, runnable -> {
            Thread thread = new Thread(runnable, "llm-heartbeat-" + seq.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }
}
