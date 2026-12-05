package com.personalspace.sso.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.personalspace.sso.account.JdbcAccountService;
import com.personalspace.sso.account.JdbcAccountService.PasswordChangeException;

/** 已登录用户的托管修改密码页面；SPA 不接触密码明文。 */
@Controller
@RequestMapping("/account/password")
public class AccountPasswordController {

    private static final Logger log = LoggerFactory.getLogger(AccountPasswordController.class);

    private final JdbcAccountService accountService;

    public AccountPasswordController(JdbcAccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    public String page(Authentication authentication, Model model,
            CsrfToken csrfToken, HttpServletResponse response) {
        return render(authentication, model, csrfToken, response);
    }

    @PostMapping
    public String changePassword(
            @RequestParam(defaultValue = "") String currentPassword,
            @RequestParam(defaultValue = "") String newPassword,
            @RequestParam(defaultValue = "") String confirmPassword,
            Authentication authentication, Model model,
            CsrfToken csrfToken, HttpServletRequest request, HttpServletResponse response) {
        try {
            accountService.changePassword(
                    authentication.getName(), currentPassword, newPassword, confirmPassword);
        } catch (PasswordChangeException ex) {
            model.addAttribute("error", ex.getMessage());
            return render(authentication, model, csrfToken, response);
        } catch (DataAccessException ex) {
            log.error("修改密码时数据库操作失败，登录名={}", authentication.getName(), ex);
            model.addAttribute("error", "暂时无法修改密码，请稍后重试");
            return render(authentication, model, csrfToken, response);
        }

        // 数据库事务已经提交，再注销当前 SSO 会话并要求使用新密码登录。
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        return "redirect:/login?passwordChanged";
    }

    private String render(Authentication authentication, Model model,
            CsrfToken csrfToken, HttpServletResponse response) {
        response.setBufferSize(65536);
        csrfToken.getToken();
        model.addAttribute("username", authentication.getName());
        return "account/password";
    }
}
