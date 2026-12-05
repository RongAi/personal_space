package com.personalspace.restart.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalspace.restart.rbac.PermissionResolver;
import com.personalspace.restart.rbac.RequirePermission;
import com.personalspace.restart.rbac.SsoRbacClient;
import com.personalspace.restart.service.ActorFactory;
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

/** 权限点目录 BFF。 */
@RestController
@RequestMapping("/api/restart/admin/permissions")
public class PermissionAdminController {

    private final SsoRbacClient sso;
    private final ActorFactory actors;
    private final PermissionResolver permissions;

    public PermissionAdminController(SsoRbacClient sso, ActorFactory actors,
                                     PermissionResolver permissions) {
        this.sso = sso;
        this.actors = actors;
        this.permissions = permissions;
    }

    @GetMapping
    @RequirePermission("sso:permission:read")
    public JsonNode list(
            @RequestParam(required = false) String appCode,
            @RequestParam(required = false) String moduleCode,
            @RequestParam(required = false) String permType,
            @RequestParam(required = false) String status) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/internal/admin/permissions");
        if (appCode != null && !appCode.isBlank()) {
            builder.queryParam("appCode", appCode);
        }
        if (moduleCode != null && !moduleCode.isBlank()) {
            builder.queryParam("moduleCode", moduleCode);
        }
        if (permType != null && !permType.isBlank()) {
            builder.queryParam("permType", permType);
        }
        if (status != null && !status.isBlank()) {
            builder.queryParam("status", status);
        }
        return sso.get(builder.build().encode().toUriString());
    }

    @PostMapping
    @RequirePermission("sso:permission:sync")
    public ResponseEntity<JsonNode> create(@AuthenticationPrincipal Jwt jwt,
                                           @RequestBody JsonNode body) {
        JsonNode created = sso.post("/internal/admin/permissions", body, actors.member(jwt).subject());
        permissions.evictAll();
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{permCode}")
    @RequirePermission("sso:permission:sync")
    public JsonNode update(@AuthenticationPrincipal Jwt jwt, @PathVariable String permCode,
                           @RequestBody JsonNode body) {
        JsonNode updated = sso.put("/internal/admin/permissions/" + permCode,
                body, actors.member(jwt).subject());
        permissions.evictAll();
        return updated;
    }

    @DeleteMapping("/{permCode}")
    @RequirePermission("sso:permission:sync")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String permCode) {
        sso.delete("/internal/admin/permissions/" + permCode, actors.member(jwt).subject());
        permissions.evictAll();
    }

    @PostMapping("/sync")
    @RequirePermission("sso:permission:sync")
    public JsonNode sync(@AuthenticationPrincipal Jwt jwt,
                         @RequestBody(required = false) JsonNode body) {
        JsonNode result = sso.post("/internal/admin/permissions/sync",
                body == null ? java.util.Map.of() : body, actors.member(jwt).subject());
        permissions.evictAll();
        return result;
    }
}
