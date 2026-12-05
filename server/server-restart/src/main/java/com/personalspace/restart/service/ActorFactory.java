package com.personalspace.restart.service;

import com.personalspace.restart.directory.DirectoryService;
import com.personalspace.restart.error.ApiException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class ActorFactory {

    private final DirectoryService directory;

    public ActorFactory(DirectoryService directory) {
        this.directory = directory;
    }

    public Actor admin(Jwt jwt) {
        Actor actor = Actor.from(jwt, false);
        DirectoryService.Member member = directory.findActiveMember(actor.subject())
                .filter(DirectoryService.Member::admin)
                .orElseThrow(() -> ApiException.forbidden("需要有效管理员成员身份"));
        return new Actor(actor.subject(), member.username(), true);
    }

    /** 管理端成员门禁：只要求有效活跃成员，细粒度权限由 {@code @RequirePermission} 裁决。 */
    public Actor member(Jwt jwt) {
        Actor actor = Actor.from(jwt, false);
        DirectoryService.Member member = directory.findActiveMember(actor.subject())
                .orElseThrow(() -> ApiException.forbidden("需要有效成员身份"));
        return new Actor(actor.subject(), member.username(), member.admin());
    }
}
