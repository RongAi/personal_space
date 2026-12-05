package com.personalspace.restart.service;

import com.personalspace.restart.error.ApiException;
import org.springframework.security.oauth2.jwt.Jwt;

public record Actor(String subject, String username, boolean admin) {

    public static Actor from(Jwt jwt, boolean admin) {
        if (jwt == null || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
            throw ApiException.unauthorized("JWT 缺少 subject");
        }
        String username = jwt.getClaimAsString("preferred_username");
        if (username == null || username.isBlank()) {
            username = jwt.getSubject();
        }
        return new Actor(jwt.getSubject(), username, admin);
    }
}
