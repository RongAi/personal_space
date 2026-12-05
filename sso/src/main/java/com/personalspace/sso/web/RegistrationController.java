package com.personalspace.sso.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.personalspace.sso.account.JdbcAccountService;
import com.personalspace.sso.account.JdbcAccountService.RegistrationException;

/** 自助注册页面与提交；注册成功后只返回登录页，不自动建立 SSO 会话。 */
@Controller
@RequestMapping("/register")
public class RegistrationController {

    private static final Logger log = LoggerFactory.getLogger(RegistrationController.class);

    private final JdbcAccountService accountService;
    private final RegistrationRateLimiter rateLimiter;

    public RegistrationController(JdbcAccountService accountService,
            RegistrationRateLimiter rateLimiter) {
        this.accountService = accountService;
        this.rateLimiter = rateLimiter;
    }

    @GetMapping
    public String page(CsrfToken csrfToken, HttpServletResponse response) {
        return render(csrfToken, response);
    }

    @PostMapping
    public String register(
            @RequestParam(defaultValue = "") String loginId,
            @RequestParam(defaultValue = "") String displayName,
            @RequestParam(defaultValue = "") String password,
            @RequestParam(defaultValue = "") String confirmPassword,
            Model model, CsrfToken csrfToken,
            HttpServletRequest request, HttpServletResponse response) {
        model.addAttribute("loginId", loginId);
        model.addAttribute("displayName", displayName);

        if (!rateLimiter.tryAcquire(request)) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            model.addAttribute("error", "注册请求过于频繁，请稍后再试");
            return render(csrfToken, response);
        }

        try {
            accountService.register(loginId, displayName, password, confirmPassword);
        } catch (RegistrationException ex) {
            model.addAttribute("error", ex.getMessage());
            return render(csrfToken, response);
        } catch (DataAccessException ex) {
            log.error("注册时数据库操作失败，登录名={}", loginId, ex);
            model.addAttribute("error", "暂时无法注册，请稍后重试");
            return render(csrfToken, response);
        }
        return "redirect:/login?registered";
    }

    private String render(CsrfToken csrfToken, HttpServletResponse response) {
        response.setBufferSize(65536);
        csrfToken.getToken();
        return "register";
    }
}
