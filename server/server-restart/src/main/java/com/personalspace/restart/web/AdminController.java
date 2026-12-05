package com.personalspace.restart.web;

import com.personalspace.restart.content.Content;
import com.personalspace.restart.content.ContentEvent;
import com.personalspace.restart.content.ContentInput;
import com.personalspace.restart.content.ContentStatus;
import com.personalspace.restart.content.ContentType;
import com.personalspace.restart.content.Page;
import com.personalspace.restart.content.PageQuery;
import com.personalspace.restart.directory.DirectoryService;
import com.personalspace.restart.directory.SsoAdminAccountClient;
import com.personalspace.restart.rbac.RequirePermission;
import com.personalspace.restart.service.ActorFactory;
import com.personalspace.restart.service.AdminService;
import com.personalspace.restart.service.ContentService;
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

import java.util.List;

@RestController
@RequestMapping("/api/restart/admin")
public class AdminController {

    private final ContentService contents;
    private final AdminService admin;
    private final ActorFactory actors;

    public AdminController(ContentService contents, AdminService admin, ActorFactory actors) {
        this.contents = contents;
        this.admin = admin;
        this.actors = actors;
    }

    @GetMapping("/overview")
    @RequirePermission({"rp-portal:content:read", "rp-portal:user:read"})
    public AdminService.Overview overview(@AuthenticationPrincipal Jwt jwt) {
        return admin.overview(actors.member(jwt));
    }

    @GetMapping("/users")
    @RequirePermission({"rp-portal:user:read", "sso:role:assign"})
    public Page<DirectoryService.DirectoryUser> users(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return admin.users(actors.member(jwt), PageQuery.of(page, size, q));
    }

    @PostMapping("/users")
    @RequirePermission("rp-portal:user:create")
    public ResponseEntity<SsoAdminAccountClient.CreatedUser> createUser(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody SsoAdminAccountClient.CreateUserRequest input) {
        SsoAdminAccountClient.CreatedUser created = admin.createUser(actors.member(jwt), input);
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(created);
    }

    @PutMapping("/users/{id}")
    @RequirePermission("rp-portal:user:update")
    public DirectoryService.DirectoryUser updateUser(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id,
            @RequestBody SsoAdminAccountClient.UpdateUserRequest input) {
        return admin.updateUser(actors.member(jwt), id, input);
    }

    @DeleteMapping("/users/{id}")
    @RequirePermission("rp-portal:user:delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteUser(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        admin.deleteUser(actors.member(jwt), id);
    }

    @PostMapping("/users/{id}/password-reset")
    @RequirePermission("rp-portal:user:reset-password")
    public ResponseEntity<SsoAdminAccountClient.PasswordReset> resetPassword(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable long id) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(admin.resetPassword(actors.member(jwt), id));
    }

    @GetMapping("/contents")
    @RequirePermission("rp-portal:content:read")
    public Page<Content> list(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) ContentType type,
            @RequestParam(required = false) ContentStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return contents.adminContents(actors.member(jwt), type, status, PageQuery.of(page, size, q));
    }

    @PostMapping("/contents")
    @RequirePermission("rp-portal:content:create")
    @ResponseStatus(HttpStatus.CREATED)
    public Content create(@AuthenticationPrincipal Jwt jwt, @RequestBody ContentInput input) {
        return contents.createAdmin(actors.member(jwt), input);
    }

    @GetMapping("/contents/{id}")
    @RequirePermission("rp-portal:content:read")
    public Content get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return contents.adminContent(actors.member(jwt), id);
    }

    @PutMapping("/contents/{id}")
    @RequirePermission("rp-portal:content:update")
    public Content update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                          @RequestBody ContentInput input) {
        return contents.updateAdmin(actors.member(jwt), id, input);
    }

    @DeleteMapping("/contents/{id}")
    @RequirePermission("rp-portal:content:delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                       @RequestParam(required = false) Long version,
                       @RequestBody(required = false) VersionRequest body) {
        contents.deleteAdmin(actors.member(jwt), id, VersionRequest.resolve(version, body));
    }

    @PostMapping("/contents/{id}/approve")
    @RequirePermission("rp-portal:content:approve")
    public Content approve(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                           @RequestParam(required = false) Long version,
                           @RequestBody(required = false) VersionRequest body) {
        return contents.approve(actors.member(jwt), id, VersionRequest.resolve(version, body));
    }

    @PostMapping("/contents/{id}/reject")
    @RequirePermission("rp-portal:content:approve")
    public Content reject(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                          @RequestParam(required = false) Long version,
                          @RequestBody(required = false) RejectRequest body) {
        Long resolvedVersion = version != null ? version : body == null ? null : body.version();
        String reason = body == null ? null : body.reason();
        return contents.reject(actors.member(jwt), id, resolvedVersion, reason);
    }

    @PostMapping("/contents/{id}/publish")
    @RequirePermission("rp-portal:content:publish")
    public Content publish(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                           @RequestParam(required = false) Long version,
                           @RequestBody(required = false) VersionRequest body) {
        return contents.publish(actors.member(jwt), id, VersionRequest.resolve(version, body));
    }

    @PostMapping("/contents/{id}/archive")
    @RequirePermission("rp-portal:content:publish")
    public Content archive(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                           @RequestParam(required = false) Long version,
                           @RequestBody(required = false) VersionRequest body) {
        return contents.archive(actors.member(jwt), id, VersionRequest.resolve(version, body));
    }

    @GetMapping("/contents/{id}/events")
    @RequirePermission("rp-portal:content:read")
    public List<ContentEvent> events(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return contents.events(actors.member(jwt), id);
    }
}
