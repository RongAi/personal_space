package com.personalspace.llm.channel;

import com.personalspace.llm.error.ApiException;
import com.personalspace.llm.error.Codes;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * Base URL 与 SSRF 校验：只允许 https，http 仅限本机且必须显式开启私网开关。
 */
public final class BaseUrlValidator {

    private BaseUrlValidator() {
    }

    public static String normalizeAndValidate(String raw, boolean allowPrivateNetwork) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "Base URL 不能为空");
        }
        String normalized = raw.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        URI uri;
        try {
            uri = new URI(normalized);
        } catch (URISyntaxException ex) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "Base URL 格式不正确");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "Base URL 只支持 http 或 https");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "Base URL 缺少主机名");
        }
        if (uri.getUserInfo() != null) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "Base URL 不允许包含用户信息");
        }
        if (uri.getQuery() != null || uri.getFragment() != null) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "Base URL 不允许包含查询串或锚点");
        }
        if ("http".equals(scheme)) {
            if (!isLoopback(host)) {
                throw ApiException.badRequest(Codes.INVALID_REQUEST, "http 仅允许本机地址（127.0.0.1 / localhost）");
            }
            if (!allowPrivateNetwork) {
                throw ApiException.badRequest(Codes.INVALID_REQUEST,
                        "访问本机地址需开启 llm.http.allow-private-network");
            }
        } else if (!allowPrivateNetwork) {
            rejectPrivateHost(host);
        }
        return normalized;
    }

    private static boolean isLoopback(String host) {
        String value = host.toLowerCase(Locale.ROOT);
        return value.equals("127.0.0.1") || value.equals("localhost") || value.equals("[::1]") || value.equals("::1");
    }

    private static void rejectPrivateHost(String host) {
        String value = host.toLowerCase(Locale.ROOT);
        if (value.equals("localhost") || value.endsWith(".localhost") || value.equals("metadata.google.internal")) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "不允许访问本机或云元数据地址");
        }
        if (value.startsWith("[") && value.endsWith("]")) {
            value = value.substring(1, value.length() - 1);
        }
        if (value.contains(":")) {
            if (value.equals("::1") || value.equals("::") || value.startsWith("fc") || value.startsWith("fd")
                    || value.startsWith("fe80")) {
                throw ApiException.badRequest(Codes.INVALID_REQUEST, "不允许访问私有 IPv6 地址");
            }
            return;
        }
        String[] parts = value.split("\\.");
        if (parts.length != 4) {
            return;
        }
        try {
            int a = Integer.parseInt(parts[0]);
            int b = Integer.parseInt(parts[1]);
            if (a == 10
                    || (a == 172 && b >= 16 && b <= 31)
                    || (a == 192 && b == 168)
                    || a == 127
                    || (a == 169 && b == 254)
                    || a == 0
                    || (a == 100 && b >= 64 && b <= 127)) {
                throw ApiException.badRequest(Codes.INVALID_REQUEST, "不允许访问私有 IPv4 地址");
            }
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest(Codes.INVALID_REQUEST, "Base URL 主机名不合法");
        }
    }
}
