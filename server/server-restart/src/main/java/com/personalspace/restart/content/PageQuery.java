package com.personalspace.restart.content;

import com.personalspace.restart.error.ApiException;

public record PageQuery(int page, int size, String q) {

    public static PageQuery of(int page, int size, String q) {
        if (page < 1) {
            throw ApiException.badRequest("page 必须大于等于 1");
        }
        if (size < 1 || size > 100) {
            throw ApiException.badRequest("size 必须在 1 到 100 之间");
        }
        String normalized = q == null ? null : q.trim();
        if (normalized != null && normalized.length() > 100) {
            throw ApiException.badRequest("q 最长 100 个字符");
        }
        if (normalized != null && normalized.isEmpty()) {
            normalized = null;
        }
        return new PageQuery(page, size, normalized);
    }

    public long offset() {
        return (long) (page - 1) * size;
    }
}
