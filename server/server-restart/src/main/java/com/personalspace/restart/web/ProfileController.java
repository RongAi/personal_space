package com.personalspace.restart.web;

import com.personalspace.restart.error.ApiException;
import com.personalspace.restart.profile.ProfileOptions;
import com.personalspace.restart.profile.ProfileRequest;
import com.personalspace.restart.profile.ProfileView;
import com.personalspace.restart.service.ProfileService;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 「我的现状」REST API。
 *
 * <ul>
 *   <li>GET  /api/restart/profile          —— 读取本人档案与推导结果</li>
 *   <li>PUT  /api/restart/profile          —— 保存本人档案（version 乐观锁）</li>
 *   <li>POST /api/restart/profile/reset    —— 清空本人档案</li>
 *   <li>GET  /api/restart/profile/export   —— 导出可粘贴给大模型的纯文本摘要</li>
 *   <li>GET  /api/restart/profile/options  —— 字段与枚举字典</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/restart/profile")
public class ProfileController {

    private final ProfileService service;

    public ProfileController(ProfileService service) {
        this.service = service;
    }

    @GetMapping
    public ProfileView get(@AuthenticationPrincipal Jwt jwt) {
        return service.load(subject(jwt));
    }

    @PutMapping
    public ProfileView save(@AuthenticationPrincipal Jwt jwt, @RequestBody ProfileRequest request) {
        return service.save(subject(jwt), request);
    }

    @PostMapping("/reset")
    public ProfileView reset(@AuthenticationPrincipal Jwt jwt) {
        return service.reset(subject(jwt));
    }

    @GetMapping(value = "/export", produces = "text/plain;charset=UTF-8")
    public ResponseEntity<String> export(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.parseMediaType("text/plain;charset=UTF-8"))
                .body(service.export(subject(jwt)));
    }

    @GetMapping("/options")
    public ProfileOptions.Response options() {
        return service.options();
    }

    private String subject(Jwt jwt) {
        String subject = jwt == null ? null : jwt.getSubject();
        if (subject == null || subject.isBlank()) {
            throw ApiException.unauthorized("缺少登录身份");
        }
        return subject;
    }
}
