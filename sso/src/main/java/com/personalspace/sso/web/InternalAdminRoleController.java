package com.personalspace.sso.web;

import com.personalspace.sso.rbac.RbacRoleService;
import com.personalspace.sso.rbac.RbacVersionService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** 角色、角色权限、成员授权与权限版本；仅供本机 server-restart 调用。 */
@RestController
@RequestMapping("/internal/admin")
public class InternalAdminRoleController {

    private final RbacRoleService roles;
    private final RbacVersionService versions;

    public InternalAdminRoleController(RbacRoleService roles, RbacVersionService versions) {
        this.roles = roles;
        this.versions = versions;
    }

    @GetMapping("/roles")
    public List<RbacRoleService.RoleView> list(@RequestParam(required = false) String status) {
        return roles.list(status);
    }

    @GetMapping("/roles/{roleCode}")
    public RbacRoleService.RoleDetail get(@PathVariable String roleCode) {
        return roles.find(roleCode);
    }

    @PostMapping("/roles")
    public ResponseEntity<RbacRoleService.RoleDetail> create(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @RequestBody RbacRoleService.RoleInput input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(roles.create(actor, input));
    }

    @PutMapping("/roles/{roleCode}")
    public RbacRoleService.RoleDetail update(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @PathVariable String roleCode,
            @RequestBody RbacRoleService.RoleUpdate input) {
        return roles.update(actor, roleCode, input);
    }

    @DeleteMapping("/roles/{roleCode}")
    public ResponseEntity<Void> delete(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @PathVariable String roleCode,
            @RequestParam(required = false) Long version) {
        roles.delete(actor, roleCode, version);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/roles/{roleCode}/permissions")
    public List<String> permissions(@PathVariable String roleCode) {
        return roles.permissionsOf(roleCode);
    }

    @PutMapping("/roles/{roleCode}/permissions")
    public List<String> replacePermissions(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @PathVariable String roleCode,
            @RequestBody PermissionCodes input) {
        return roles.replacePermissions(actor, roleCode, input.permissions());
    }

    @GetMapping("/members/{membershipId}/roles")
    public RbacRoleService.MemberRoles memberRoles(@PathVariable long membershipId) {
        return roles.memberRoles(membershipId);
    }

    @PutMapping("/members/{membershipId}/roles")
    public RbacRoleService.MemberRoles replaceMemberRoles(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @PathVariable long membershipId,
            @RequestBody RbacRoleService.MemberRolesInput input) {
        return roles.replaceMemberRoles(actor, membershipId, input);
    }

    @GetMapping("/rbac/version")
    public Map<String, Long> version() {
        return Map.of("version", versions.current());
    }

    public record PermissionCodes(List<String> permissions) {
    }
}
