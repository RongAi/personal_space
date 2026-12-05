package com.personalspace.restart.web;

import com.personalspace.restart.directory.DirectoryService;
import com.personalspace.restart.rbac.PermissionResolver;
import com.personalspace.restart.service.Actor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/restart")
public class MeController {

    private final DirectoryService directory;
    private final PermissionResolver permissions;

    public MeController(DirectoryService directory, PermissionResolver permissions) {
        this.directory = directory;
        this.permissions = permissions;
    }

    @GetMapping("/me")
    public MeResponse me(@AuthenticationPrincipal Jwt jwt) {
        Actor actor = Actor.from(jwt, false);
        PermissionResolver.PermissionSnapshot snapshot = permissions.resolve(actor.subject());
        return directory.findActiveMember(actor.subject())
                .map(member -> new MeResponse(actor.subject(), member.username(), member.displayName(),
                        member.roleCode(), consoleAccess(member, snapshot),
                        snapshot.roles(), snapshot.permissions(), snapshot.apps(), snapshot.version()))
                .orElseGet(() -> new MeResponse(actor.subject(), actor.username(), null, null, false,
                        List.of(), List.of(), List.of(), snapshot.version()));
    }

    /** 是否可进入管理后台：租户管理员，或拥有任意非 member 角色。 */
    private static boolean consoleAccess(DirectoryService.Member member,
                                         PermissionResolver.PermissionSnapshot snapshot) {
        return member.admin() || snapshot.roles().stream().anyMatch(role -> !"member".equals(role));
    }

    public record MeResponse(
            String subject,
            String username,
            String displayName,
            String roleCode,
            boolean admin,
            List<String> roles,
            List<String> permissions,
            List<PermissionResolver.AppAccess> apps,
            long permissionVersion
    ) {
    }
}
