package com.personalspace.restart.web;

import com.personalspace.restart.content.Content;
import com.personalspace.restart.content.ContentInput;
import com.personalspace.restart.content.ContentStatus;
import com.personalspace.restart.content.ContentType;
import com.personalspace.restart.content.Page;
import com.personalspace.restart.content.PageQuery;
import com.personalspace.restart.service.Actor;
import com.personalspace.restart.service.ContentService;
import org.springframework.http.HttpStatus;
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

@RestController
@RequestMapping("/api/restart")
public class ContentController {

    private final ContentService service;

    public ContentController(ContentService service) {
        this.service = service;
    }

    @GetMapping("/contents")
    public Page<Content> published(
            @RequestParam(required = false) ContentType type,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.published(type, PageQuery.of(page, size, q));
    }

    @GetMapping("/my/contents")
    public Page<Content> mine(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) ContentType type,
            @RequestParam(required = false) ContentStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.mine(Actor.from(jwt, false), type, status, PageQuery.of(page, size, q));
    }

    @PostMapping("/my/contents")
    @ResponseStatus(HttpStatus.CREATED)
    public Content create(@AuthenticationPrincipal Jwt jwt, @RequestBody ContentInput input) {
        return service.createMine(Actor.from(jwt, false), input);
    }

    @GetMapping("/my/contents/{id}")
    public Content get(@AuthenticationPrincipal Jwt jwt, @PathVariable long id) {
        return service.myContent(Actor.from(jwt, false), id);
    }

    @PutMapping("/my/contents/{id}")
    public Content update(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                          @RequestBody ContentInput input) {
        return service.updateMine(Actor.from(jwt, false), id, input);
    }

    @DeleteMapping("/my/contents/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                       @RequestParam(required = false) Long version,
                       @RequestBody(required = false) VersionRequest body) {
        service.deleteMine(Actor.from(jwt, false), id, VersionRequest.resolve(version, body));
    }

    @PostMapping("/my/contents/{id}/submit")
    public Content submit(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                          @RequestParam(required = false) Long version,
                          @RequestBody(required = false) VersionRequest body) {
        return service.submit(Actor.from(jwt, false), id, VersionRequest.resolve(version, body));
    }

    @PostMapping("/my/contents/{id}/withdraw")
    public Content withdraw(@AuthenticationPrincipal Jwt jwt, @PathVariable long id,
                            @RequestParam(required = false) Long version,
                            @RequestBody(required = false) VersionRequest body) {
        return service.withdraw(Actor.from(jwt, false), id, VersionRequest.resolve(version, body));
    }
}
