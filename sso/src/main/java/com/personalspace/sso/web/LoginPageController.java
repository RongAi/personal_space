package com.personalspace.sso.web;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * 托管登录页路由：GET /login 渲染品牌化登录模板（templates/login.html）。
 *
 * <p>仅负责渲染 GET /login；表单提交 POST /login 由 Spring Security 表单登录过滤器处理，
 * 不在此控制器内。登录失败 → 重定向 /login?error；登出 → /login?logout。</p>
 */
@Controller
public class LoginPageController {

    /**
     * 登录页模板体积较大（完整视觉样式 + 表单），需在渲染前完成两件事：
     *
     * <ol>
     *   <li>把响应缓冲区抬到 64KB，避免写满 Tomcat 默认 8KB 后提前 flush、响应被提交；</li>
     *   <li>调用 {@link CsrfToken#getToken()} 强制物化令牌（Spring Security 6 默认是延迟
     *       Supplier，仅注入参数并不会创建会话），否则渲染到 {@code th:action} 时才初始化，
     *       会抛 “Cannot create a session after the response has been committed” 并截断页面。</li>
     * </ol>
     */
    @GetMapping("/login")
    public String login(CsrfToken csrfToken, HttpServletResponse response) {
        response.setBufferSize(65536);
        csrfToken.getToken();
        return "login";
    }
}
