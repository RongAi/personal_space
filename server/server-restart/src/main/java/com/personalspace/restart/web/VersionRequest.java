package com.personalspace.restart.web;

public record VersionRequest(Long version) {
    static Long resolve(Long queryVersion, VersionRequest body) {
        return queryVersion != null ? queryVersion : body == null ? null : body.version();
    }
}
