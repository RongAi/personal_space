package com.personalspace.llm.audit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * 操作者信息：JWT subject、用户名与客户端 IP，仅用于审计与调用归属。
 */
public record Actor(String subject, String username, String clientIp) {

    public static Actor of(Jwt jwt, HttpServletRequest request) {
        String subject = jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()
                ? "anonymous" : jwt.getSubject();
        String username = jwt == null ? null : jwt.getClaimAsString("preferred_username");
        if (username == null || username.isBlank()) {
            username = subject;
        }
        String ip = request.getHeader("X-Real-IP");
        if (ip == null || ip.isBlank()) {
            ip = request.getHeader("X-Forwarded-For");
        }
        if (ip == null || ip.isBlank()) {
            ip = request.getRemoteAddr();
        }
        if (ip != null && ip.contains(",")) {
            ip = ip.substring(0, ip.indexOf(',')).trim();
        }
        if (ip != null && ip.length() > 39) {
            ip = ip.substring(0, 39);
        }
        return new Actor(subject, username, ip);
    }
}
