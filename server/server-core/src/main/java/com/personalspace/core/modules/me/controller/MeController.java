package com.personalspace.core.modules.me.controller;

import com.personalspace.common.tenant.TenantContext;
import com.personalspace.common.web.ApiResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 示例控制器：验证服务启动与鉴权链路。
 *
 * <p>GET /api/v1/me：要求认证（无 token 返回 401）；返回当前用户占位信息（sub + tid）。
 * 后续实现按 tid+sub 实时查 membership + role_policy，返回脱敏后的用户/角色信息。
 */
@RestController
@RequestMapping("/api/v1")
public class MeController {

    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me(@AuthenticationPrincipal Jwt jwt) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("sub", jwt.getSubject());
        info.put("tid", TenantContext.get());
        info.put("placeholder", true);
        return ApiResponse.success(info);
    }
}
