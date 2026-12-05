package com.personalspace.sso.web;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/** 注册接口的进程内固定窗口限制；不挂载到登录或修改密码请求。 */
@Component
public class RegistrationRateLimiter {

    static final int MAX_ATTEMPTS = 5;
    static final long WINDOW_MILLIS = Duration.ofMinutes(10).toMillis();

    private final ConcurrentMap<String, Window> windows = new ConcurrentHashMap<>();
    private final Clock clock;

    public RegistrationRateLimiter() {
        this(Clock.systemUTC());
    }

    RegistrationRateLimiter(Clock clock) {
        this.clock = clock;
    }

    boolean tryAcquire(HttpServletRequest request) {
        String clientIp = resolveClientIp(request);
        long now = clock.millis();
        AtomicBoolean allowed = new AtomicBoolean();
        windows.compute(clientIp, (key, current) -> {
            if (current == null || now - current.startedAt() >= WINDOW_MILLIS) {
                allowed.set(true);
                return new Window(now, 1);
            }
            if (current.count() >= MAX_ATTEMPTS) {
                return current;
            }
            allowed.set(true);
            return new Window(current.startedAt(), current.count() + 1);
        });

        // 避免长期运行时保留大量已经过期的客户端窗口。
        if (windows.size() > 1024) {
            windows.entrySet().removeIf(entry ->
                    now - entry.getValue().startedAt() >= WINDOW_MILLIS);
        }
        return allowed.get();
    }

    static String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (isLoopback(remoteAddr)) {
            String forwardedFor = request.getHeader("X-Forwarded-For");
            if (forwardedFor != null) {
                String first = forwardedFor.split(",", 2)[0].trim();
                if (!first.isEmpty()) {
                    return first;
                }
            }
        }
        return remoteAddr == null || remoteAddr.isBlank() ? "unknown" : remoteAddr;
    }

    private static boolean isLoopback(String address) {
        if (address == null || address.isBlank()) {
            return false;
        }
        try {
            return InetAddress.getByName(address).isLoopbackAddress();
        } catch (UnknownHostException ex) {
            return false;
        }
    }

    private record Window(long startedAt, int count) {
    }
}
