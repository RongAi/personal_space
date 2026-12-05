package com.personalspace.sso.web;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.ui.ExtendedModelMap;

import com.personalspace.sso.account.JdbcAccountService;
import com.personalspace.sso.account.JdbcAccountService.RegistrationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RegistrationControllerTest {

    private JdbcAccountService accountService;
    private RegistrationRateLimiter rateLimiter;
    private CsrfToken csrfToken;
    private RegistrationController controller;
    private MockHttpServletRequest request;
    private MockHttpServletResponse response;
    private ExtendedModelMap model;

    @BeforeEach
    void setUp() {
        accountService = mock(JdbcAccountService.class);
        rateLimiter = mock(RegistrationRateLimiter.class);
        csrfToken = mock(CsrfToken.class);
        when(csrfToken.getToken()).thenReturn("csrf-token");
        when(rateLimiter.tryAcquire(any())).thenReturn(true);
        controller = new RegistrationController(accountService, rateLimiter);
        request = new MockHttpServletRequest("POST", "/register");
        response = new MockHttpServletResponse();
        model = new ExtendedModelMap();
    }

    @Test
    void successfulRegistrationRedirectsToLoginWithoutAuthenticating() {
        String view = controller.register("new_user", "新用户", "abc12345", "abc12345",
                model, csrfToken, request, response);

        assertThat(view).isEqualTo("redirect:/login?registered");
        verify(accountService).register("new_user", "新用户", "abc12345", "abc12345");
    }

    @Test
    void duplicateLoginIdRendersFriendlyErrorWithoutPasswordModelAttributes() {
        doThrow(new RegistrationException("账号已存在")).when(accountService)
                .register("existing", "新用户", "abc12345", "abc12345");

        String view = controller.register("existing", "新用户", "abc12345", "abc12345",
                model, csrfToken, request, response);

        assertThat(view).isEqualTo("register");
        assertThat(model.get("error")).isEqualTo("账号已存在");
        assertThat(model.get("loginId")).isEqualTo("existing");
        assertThat(model.get("displayName")).isEqualTo("新用户");
        assertThat(model).doesNotContainKeys("password", "confirmPassword");
    }

    @Test
    void databaseFailureReturnsGenericError() {
        doThrow(new DataIntegrityViolationException("membership failed")).when(accountService)
                .register("new_user", "新用户", "abc12345", "abc12345");

        String view = controller.register("new_user", "新用户", "abc12345", "abc12345",
                model, csrfToken, request, response);

        assertThat(view).isEqualTo("register");
        assertThat(model.get("error")).isEqualTo("暂时无法注册，请稍后重试");
    }

    @Test
    void rateLimitedRequestReturns429WithoutLookingUpAccount() {
        when(rateLimiter.tryAcquire(request)).thenReturn(false);

        String view = controller.register("unknown", "新用户", "abc12345", "abc12345",
                model, csrfToken, request, response);

        assertThat(view).isEqualTo("register");
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(model.get("error")).isEqualTo("注册请求过于频繁，请稍后再试");
        verifyNoInteractions(accountService);
    }
}
