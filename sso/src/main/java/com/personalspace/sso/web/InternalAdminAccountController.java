package com.personalspace.sso.web;

import com.personalspace.sso.account.ManagedAccountException;
import com.personalspace.sso.account.ManagedAccountService;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 仅供本机 server-restart 调用的账号管理接口。 */
@RestController
@RequestMapping("/internal/admin/users")
public class InternalAdminAccountController {

    private final ManagedAccountService accounts;

    public InternalAdminAccountController(ManagedAccountService accounts) {
        this.accounts = accounts;
    }

    @PostMapping
    public ResponseEntity<ManagedAccountService.CreatedUser> create(
            @RequestHeader("X-Actor-Subject") String actor,
            @RequestBody CreateRequest request) {
        ManagedAccountService.CreatedUser created = accounts.create(
                actor, request.loginId(), request.displayName(), request.roleCode());
        return ResponseEntity.status(HttpStatus.CREATED)
                .cacheControl(CacheControl.noStore())
                .body(created);
    }

    @PutMapping("/{membershipId}")
    public ManagedAccountService.ManagedUser update(
            @RequestHeader("X-Actor-Subject") String actor,
            @PathVariable long membershipId,
            @RequestBody UpdateRequest request) {
        return accounts.update(actor, membershipId,
                request.displayName(), request.roleCode(), request.status());
    }

    @DeleteMapping("/{membershipId}")
    public ResponseEntity<Void> delete(
            @RequestHeader("X-Actor-Subject") String actor,
            @PathVariable long membershipId) {
        accounts.delete(actor, membershipId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{membershipId}/password-reset")
    public ResponseEntity<Map<String, String>> resetPassword(
            @RequestHeader("X-Actor-Subject") String actor,
            @PathVariable long membershipId) {
        String password = accounts.resetPassword(actor, membershipId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(Map.of("password", password));
    }

    @ExceptionHandler(ManagedAccountException.class)
    public ResponseEntity<Map<String, String>> handle(ManagedAccountException ex) {
        return ResponseEntity.status(ex.status())
                .body(Map.of("code", ex.code(), "message", ex.getMessage()));
    }

    public record CreateRequest(String loginId, String displayName, String roleCode) {
    }

    public record UpdateRequest(String displayName, String roleCode, String status) {
    }
}
