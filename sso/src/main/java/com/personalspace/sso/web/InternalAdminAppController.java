package com.personalspace.sso.web;

import com.personalspace.sso.rbac.RbacAppService;
import org.springframework.http.CacheControl;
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

/** 接入应用管理；仅供本机 server-restart 通过内部令牌调用。 */
@RestController
@RequestMapping("/internal/admin/apps")
public class InternalAdminAppController {

    private final RbacAppService apps;

    public InternalAdminAppController(RbacAppService apps) {
        this.apps = apps;
    }

    @GetMapping
    public RbacAppService.AppPage list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String appType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return apps.list(q, status, appType, page, size);
    }

    @GetMapping("/{appCode}")
    public RbacAppService.AppView get(@PathVariable String appCode) {
        return apps.get(appCode);
    }

    @PostMapping
    public ResponseEntity<RbacAppService.CreatedApp> create(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @RequestBody RbacAppService.AppInput input) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(apps.create(actor, input));
    }

    @PutMapping("/{appCode}")
    public RbacAppService.AppView update(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @PathVariable String appCode,
            @RequestParam long version,
            @RequestBody RbacAppService.AppInput input) {
        return apps.update(actor, appCode, version, input);
    }

    @DeleteMapping("/{appCode}")
    public ResponseEntity<Void> delete(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @PathVariable String appCode,
            @RequestParam long version) {
        apps.delete(actor, appCode, version);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{appCode}/status")
    public RbacAppService.AppView changeStatus(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @PathVariable String appCode,
            @RequestParam long version,
            @RequestBody StatusInput input) {
        return apps.changeStatus(actor, appCode, input.status(), version);
    }

    @PutMapping("/{appCode}/endpoints")
    public RbacAppService.AppView replaceEndpoints(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @PathVariable String appCode,
            @RequestBody RbacAppService.EndpointsInput input) {
        return apps.replaceEndpoints(actor, appCode, input);
    }

    @PutMapping("/{appCode}/scopes")
    public RbacAppService.AppView replaceScopes(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @PathVariable String appCode,
            @RequestBody RbacAppService.ScopesInput input) {
        return apps.replaceScopes(actor, appCode, input);
    }

    @PostMapping("/{appCode}/secret/rotate")
    public ResponseEntity<RbacAppService.RotatedSecret> rotateSecret(
            @RequestHeader(value = "X-Actor-Subject", required = false) String actor,
            @PathVariable String appCode) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(apps.rotateSecret(actor, appCode));
    }

    public record StatusInput(String status) {
    }
}
