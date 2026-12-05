package com.personalspace.sso.rbac;

import java.net.URI;
import java.net.URISyntaxException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** RBAC 写入路径的参数校验与通用工具。 */
final class RbacCodes {

    private static final Pattern CODE = Pattern.compile("[a-z0-9][a-z0-9-]{0,31}");
    private static final Pattern CLIENT_ID = Pattern.compile("[a-z0-9][a-z0-9._-]{0,63}");
    private static final Pattern SCOPE = Pattern.compile("[a-z0-9][a-z0-9._:-]{0,63}");
    private static final SecureRandom RANDOM = new SecureRandom();

    private RbacCodes() {
    }

    static String code(String value, String field) {
        String normalized = normalize(value);
        if (!CODE.matcher(normalized).matches()) {
            throw RbacException.badRequest("VALIDATION_FAILED",
                    field + " 须为 1–32 位小写字母、数字或连字符，且以字母或数字开头");
        }
        return normalized;
    }

    static String clientId(String value) {
        String normalized = normalize(value);
        if (!CLIENT_ID.matcher(normalized).matches()) {
            throw RbacException.badRequest("VALIDATION_FAILED",
                    "clientId 须为 1–64 位小写字母、数字、点、下划线或连字符");
        }
        return normalized;
    }

    static String scope(String value) {
        String normalized = normalize(value);
        if (!SCOPE.matcher(normalized).matches()) {
            throw RbacException.badRequest("VALIDATION_FAILED",
                    "scope 须为 1–64 位小写字母、数字或 . _ : - 字符");
        }
        return normalized;
    }

    static String text(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw RbacException.badRequest("VALIDATION_FAILED", field + " 不能为空");
        }
        String trimmed = value.strip();
        if (trimmed.codePointCount(0, trimmed.length()) > maxLength) {
            throw RbacException.badRequest("VALIDATION_FAILED",
                    field + " 长度不能超过 " + maxLength + " 个字符");
        }
        if (trimmed.codePoints().anyMatch(Character::isISOControl)) {
            throw RbacException.badRequest("VALIDATION_FAILED", field + " 不能包含控制字符");
        }
        return trimmed;
    }

    static String optionalText(String value, int maxLength) {
        if (value == null) {
            return "";
        }
        String trimmed = value.strip();
        if (trimmed.codePointCount(0, trimmed.length()) > maxLength) {
            throw RbacException.badRequest("VALIDATION_FAILED", "长度不能超过 " + maxLength + " 个字符");
        }
        if (trimmed.codePoints().anyMatch(Character::isISOControl)) {
            throw RbacException.badRequest("VALIDATION_FAILED", "不能包含控制字符");
        }
        return trimmed;
    }

    /** 回调整体白名单：绝对地址、禁通配、禁 fragment；非私网地址必须 https。 */
    static String absoluteUri(String value, String field, boolean originOnly) {
        String candidate = value == null ? "" : value.trim();
        if (candidate.isEmpty()) {
            throw RbacException.invalidUri(field + " 不能为空");
        }
        if (candidate.contains("*") || candidate.contains("%")) {
            throw RbacException.invalidUri(field + " 不允许通配符");
        }
        URI uri;
        try {
            uri = new URI(candidate);
        } catch (URISyntaxException ex) {
            throw RbacException.invalidUri(field + " 不是合法的 URI");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw RbacException.invalidUri(field + " 仅支持 http/https");
        }
        if (uri.getHost() == null || uri.getHost().isBlank()) {
            throw RbacException.invalidUri(field + " 缺少主机名");
        }
        if (uri.getFragment() != null) {
            throw RbacException.invalidUri(field + " 不允许包含 fragment");
        }
        if (uri.getUserInfo() != null) {
            throw RbacException.invalidUri(field + " 不允许包含用户信息");
        }
        if (scheme.equals("http") && !isPrivateHost(uri.getHost())) {
            throw RbacException.invalidUri(field + " 必须使用 https（本地或内网地址除外）");
        }
        if (originOnly) {
            if (uri.getQuery() != null) {
                throw RbacException.invalidUri(field + " 必须是纯 origin，不含查询参数");
            }
            String path = uri.getPath();
            if (path != null && !path.isEmpty() && !path.equals("/")) {
                throw RbacException.invalidUri(field + " 必须是纯 origin，不含路径");
            }
        }
        return candidate;
    }

    static List<String> dedupe(List<String> values) {
        if (values == null) {
            return List.of();
        }
        return values.stream()
                .map(v -> v == null ? "" : v.trim())
                .filter(v -> !v.isEmpty())
                .distinct()
                .toList();
    }

    static String newSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isPrivateHost(String host) {
        String normalized = host.toLowerCase(Locale.ROOT);
        if (normalized.equals("localhost") || normalized.equals("::1")
                || normalized.startsWith("127.") || normalized.endsWith(".local")) {
            return true;
        }
        String[] parts = normalized.split("\\.");
        if (parts.length != 4) {
            return false;
        }
        try {
            int first = Integer.parseInt(parts[0]);
            int second = Integer.parseInt(parts[1]);
            return first == 10
                    || (first == 172 && second >= 16 && second <= 31)
                    || (first == 192 && second == 168);
        } catch (NumberFormatException ex) {
            return false;
        }
    }
}
