package com.personalspace.restart.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalspace.restart.error.ApiException;
import com.personalspace.restart.rbac.PermissionResolver;
import com.personalspace.restart.rbac.RequirePermission;
import com.personalspace.restart.rbac.SsoRbacClient;
import com.personalspace.restart.service.ActorFactory;
import com.personalspace.restart.task.TaskModuleRepository;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

/** 应用管理 BFF：转发到 SSO 内部管理 API，并在写操作后失效权限缓存。 */
@RestController
@RequestMapping("/api/restart/admin/apps")
public class AppAdminController {

    private final SsoRbacClient sso;
    private final ActorFactory actors;
    private final PermissionResolver permissions;
    private final TaskModuleRepository modules;

    public AppAdminController(SsoRbacClient sso, ActorFactory actors, PermissionResolver permissions,
                              TaskModuleRepository modules) {
        this.sso = sso;
        this.actors = actors;
        this.permissions = permissions;
        this.modules = modules;
    }

    @GetMapping
    @RequirePermission("sso:app:read")
    public JsonNode list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String appType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/internal/admin/apps")
                .queryParam("page", Math.max(page, 1))
                .queryParam("size", Math.min(Math.max(size, 1), 100));
        if (q != null && !q.isBlank()) {
            builder.queryParam("q", q);
        }
        if (status != null && !status.isBlank()) {
            builder.queryParam("status", status);
        }
        if (appType != null && !appType.isBlank()) {
            builder.queryParam("appType", appType);
        }
        return sso.get(builder.build().encode().toUriString());
    }

    @GetMapping("/{appCode}")
    @RequirePermission("sso:app:read")
    public JsonNode get(@PathVariable String appCode) {
        return sso.get("/internal/admin/apps/" + appCode);
    }

    @PostMapping
    @RequirePermission("sso:app:create")
    public ResponseEntity<JsonNode> create(@AuthenticationPrincipal Jwt jwt, @RequestBody JsonNode body) {
        JsonNode created = sso.post("/internal/admin/apps", body, actors.member(jwt).subject());
        permissions.evictAll();
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(created);
    }

    @PutMapping("/{appCode}")
    @RequirePermission("sso:app:update")
    public JsonNode update(@AuthenticationPrincipal Jwt jwt, @PathVariable String appCode,
                           @RequestParam long version, @RequestBody JsonNode body) {
        JsonNode updated = sso.put("/internal/admin/apps/" + appCode + "?version=" + version,
                body, actors.member(jwt).subject());
        permissions.evictAll();
        return updated;
    }

    @DeleteMapping("/{appCode}")
    @RequirePermission("sso:app:delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String appCode,
                       @RequestParam long version) {
        long referencing = modules.countByApp(appCode);
        if (referencing > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "APP_IN_USE",
                    "该应用下仍有 " + referencing + " 个业务模块，请先迁移或删除模块");
        }
        sso.delete("/internal/admin/apps/" + appCode + "?version=" + version,
                actors.member(jwt).subject());
        permissions.evictAll();
    }

    @PutMapping("/{appCode}/status")
    @RequirePermission("sso:app:update")
    public JsonNode changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable String appCode,
                                 @RequestParam long version, @RequestBody JsonNode body) {
        JsonNode updated = sso.put("/internal/admin/apps/" + appCode + "/status?version=" + version,
                body, actors.member(jwt).subject());
        permissions.evictAll();
        return updated;
    }

    @PutMapping("/{appCode}/endpoints")
    @RequirePermission("sso:app:update")
    public JsonNode replaceEndpoints(@AuthenticationPrincipal Jwt jwt, @PathVariable String appCode,
                                     @RequestBody JsonNode body) {
        JsonNode updated = sso.put("/internal/admin/apps/" + appCode + "/endpoints",
                body, actors.member(jwt).subject());
        permissions.evictAll();
        return updated;
    }

    @PutMapping("/{appCode}/scopes")
    @RequirePermission("sso:app:update")
    public JsonNode replaceScopes(@AuthenticationPrincipal Jwt jwt, @PathVariable String appCode,
                                  @RequestBody JsonNode body) {
        JsonNode updated = sso.put("/internal/admin/apps/" + appCode + "/scopes",
                body, actors.member(jwt).subject());
        permissions.evictAll();
        return updated;
    }

    @PostMapping("/{appCode}/secret/rotate")
    @RequirePermission("sso:app:rotate-secret")
    public ResponseEntity<JsonNode> rotateSecret(@AuthenticationPrincipal Jwt jwt,
                                                 @PathVariable String appCode) {
        JsonNode rotated = sso.post("/internal/admin/apps/" + appCode + "/secret/rotate",
                actors.member(jwt).subject());
        permissions.evictAll();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(rotated);
    }
}
