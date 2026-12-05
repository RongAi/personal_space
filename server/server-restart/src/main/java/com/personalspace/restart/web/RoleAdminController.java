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

/** 角色、角色权限与成员授权 BFF。 */
@RestController
@RequestMapping("/api/restart/admin")
public class RoleAdminController {

    private final SsoRbacClient sso;
    private final ActorFactory actors;
    private final PermissionResolver permissions;

    public RoleAdminController(SsoRbacClient sso, ActorFactory actors, PermissionResolver permissions) {
        this.sso = sso;
        this.actors = actors;
        this.permissions = permissions;
    }

    @GetMapping("/roles")
    @RequirePermission("sso:role:read")
    public JsonNode list(@RequestParam(required = false) String status) {
        String path = status == null || status.isBlank()
                ? "/internal/admin/roles"
                : "/internal/admin/roles?status=" + status;
        return sso.get(path);
    }

    @GetMapping("/roles/{roleCode}")
    @RequirePermission("sso:role:read")
    public JsonNode get(@PathVariable String roleCode) {
        return sso.get("/internal/admin/roles/" + roleCode);
    }

    @PostMapping("/roles")
    @RequirePermission("sso:role:create")
    public ResponseEntity<JsonNode> create(@AuthenticationPrincipal Jwt jwt,
                                           @RequestBody JsonNode body) {
        JsonNode created = sso.post("/internal/admin/roles", body, actors.member(jwt).subject());
        permissions.evictAll();
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/roles/{roleCode}")
    @RequirePermission("sso:role:update")
    public JsonNode update(@AuthenticationPrincipal Jwt jwt, @PathVariable String roleCode,
                           @RequestBody JsonNode body) {
        JsonNode updated = sso.put("/internal/admin/roles/" + roleCode,
                body, actors.member(jwt).subject());
        permissions.evictAll();
        return updated;
    }

    @DeleteMapping("/roles/{roleCode}")
    @RequirePermission("sso:role:delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String roleCode,
                       @RequestParam(required = false) Long version) {
        String path = "/internal/admin/roles/" + roleCode
                + (version == null ? "" : "?version=" + version);
        sso.delete(path, actors.member(jwt).subject());
        permissions.evictAll();
    }

    @GetMapping("/roles/{roleCode}/permissions")
    @RequirePermission("sso:role:read")
    public JsonNode rolePermissions(@PathVariable String roleCode) {
        return sso.get("/internal/admin/roles/" + roleCode + "/permissions");
    }

    @PutMapping("/roles/{roleCode}/permissions")
    @RequirePermission("sso:role:update")
    public JsonNode replaceRolePermissions(@AuthenticationPrincipal Jwt jwt,
                                           @PathVariable String roleCode,
                                           @RequestBody JsonNode body) {
        JsonNode updated = sso.put("/internal/admin/roles/" + roleCode + "/permissions",
                body, actors.member(jwt).subject());
        permissions.evictAll();
        return updated;
    }

    @GetMapping("/members/{membershipId}/roles")
    @RequirePermission("sso:role:read")
    public JsonNode memberRoles(@PathVariable long membershipId) {
        return sso.get("/internal/admin/members/" + membershipId + "/roles");
    }

    @PutMapping("/members/{membershipId}/roles")
    @RequirePermission("sso:role:assign")
    public JsonNode replaceMemberRoles(@AuthenticationPrincipal Jwt jwt,
                                       @PathVariable long membershipId,
                                       @RequestBody JsonNode body) {
        JsonNode updated = sso.put("/internal/admin/members/" + membershipId + "/roles",
                body, actors.member(jwt).subject());
        permissions.evictAll();
        return updated;
    }
}
