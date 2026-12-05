package com.personalspace.sso.web;

import com.personalspace.sso.rbac.RbacPermissionService;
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

/** 权限点目录维护；仅供本机 server-restart 通过内部令牌调用。 */
@RestController
@RequestMapping("/internal/admin/permissions")
public class InternalAdminPermissionController {

    private final RbacPermissionService permissions;

    public InternalAdminPermissionController(RbacPermissionService permissions) {
        this.permissions = permissions;
    }

    @GetMapping
    public List<RbacPermissionService.PermissionView> list(
            @RequestParam(required = false) String appCode,
            @RequestParam(required = false) String moduleCode,
            @RequestParam(required = false) String permType,
            @RequestParam(required = false) String status) {
        return permissions.list(appCode, moduleCode, permType, status);
    }

    @PostMapping
    public ResponseEntity<RbacPermissionService.PermissionView> create(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @RequestBody RbacPermissionService.PermissionInput input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(permissions.create(actor, input));
    }

    @PutMapping("/{permCode}")
    public RbacPermissionService.PermissionView update(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @PathVariable String permCode,
            @RequestBody RbacPermissionService.PermissionUpdate input) {
        return permissions.update(actor, permCode, input);
    }

    @DeleteMapping("/{permCode}")
    public ResponseEntity<Void> delete(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @PathVariable String permCode) {
        permissions.delete(actor, permCode);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sync")
    public RbacPermissionService.SyncResult sync(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @RequestBody(required = false) RbacPermissionService.SyncInput input) {
        return permissions.sync(actor, input);
    }
}
