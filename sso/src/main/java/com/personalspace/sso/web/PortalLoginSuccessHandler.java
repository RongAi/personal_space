package com.personalspace.sso.web;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.RequestCache;

/**
 * 表单登录成功后的跳转策略。
 *
 * <p>本系统登录页由认证中心托管，而业务 SPA 的登录入口是 {@code /signin}：</p>
 * <ul>
 *   <li>若本次登录是为完成 OAuth2 授权请求（会话中存在 SavedRequest），沿用默认行为继续授权；</li>
 *   <li>否则说明用户直接打开了 {@code /login}，此时跳回 SPA 登录入口并带上 {@code continue=1}，
 *       由前端自动发起 PKCE；否则用户会停留在 SPA 首页并被再次送回登录入口，形成“登录后又回到登录页”。</li>
 * </ul>
 */
public class PortalLoginSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {

    /** 业务 SPA 的登录入口路由，与前端 router 中保持一致。 */
    static final String SPA_ENTRY_PATH = "/signin";

    private final RequestCache requestCache = new HttpSessionRequestCache();

    public PortalLoginSuccessHandler() {
        setDefaultTargetUrl(SPA_ENTRY_PATH + "?continue=1");
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
            Authentication authentication) throws IOException, ServletException {
        if (requestCache.getRequest(request, response) == null) {
            String target = SPA_ENTRY_PATH + "?continue=1";
            String redirect = request.getParameter("redirect");
            if (isSafeRelativePath(redirect)) {
                target += "&redirect=" + URLEncoder.encode(redirect, StandardCharsets.UTF_8);
            }
            clearAuthenticationAttributes(request);
            getRedirectStrategy().sendRedirect(request, response, target);
            return;
        }
        super.onAuthenticationSuccess(request, response, authentication);
    }

    /** 只接受站内相对路径，避免登录后跳转到外部站点（开放重定向）。 */
    static boolean isSafeRelativePath(String value) {
        return value != null && value.length() > 1
                && value.startsWith("/")
                && !value.startsWith("//")
                && !value.contains("\\");
    }
}
