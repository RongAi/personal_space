package com.personalspace.restart.rbac;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalspace.restart.error.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 应用目录（只读）与模块权限点同步入口；带 60 秒缓存。 */
@Component
public class AppDirectory {

    private static final Logger log = LoggerFactory.getLogger(AppDirectory.class);
    private static final Duration TTL = Duration.ofSeconds(60);

    private final SsoRbacClient sso;
    private volatile Cached cached;

    public AppDirectory(SsoRbacClient sso) {
        this.sso = sso;
    }

    public List<AppSummary> list() {
        Cached current = cached;
        if (current != null && current.expiresAt().isAfter(Instant.now())) {
            return current.apps();
        }
        JsonNode body = sso.get("/internal/admin/apps?page=1&size=100&status=active");
        List<AppSummary> apps = new ArrayList<>();
        JsonNode items = body == null ? null : body.get("items");
        if (items != null && items.isArray()) {
            for (JsonNode item : items) {
                apps.add(new AppSummary(
                        item.path("appCode").asText(),
                        item.path("clientName").asText(),
                        item.path("appType").asText(),
                        item.path("status").asText()));
            }
        }
        cached = new Cached(List.copyOf(apps), Instant.now().plus(TTL));
        return cached.apps();
    }

    public boolean exists(String appCode) {
        return list().stream().anyMatch(app -> app.appCode().equals(appCode));
    }

    public void evict() {
        cached = null;
    }

    /** 模块创建/编码变更后补齐权限点；同步失败不回滚模块写入，由权限点目录手动重试。 */
    public void syncModulePermissions(String actor, String appCode, String moduleCode, String name) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("modules", List.of(Map.of(
                "appCode", appCode,
                "moduleCode", moduleCode,
                "name", name)));
        try {
            sso.post("/internal/admin/permissions/sync", body, actor);
        } catch (ApiException ex) {
            log.warn("模块 {}:{} 权限点同步失败: {}", appCode, moduleCode, ex.getMessage());
        }
    }

    public record AppSummary(String appCode, String clientName, String appType, String status) {
    }

    private record Cached(List<AppSummary> apps, Instant expiresAt) {
    }
}
