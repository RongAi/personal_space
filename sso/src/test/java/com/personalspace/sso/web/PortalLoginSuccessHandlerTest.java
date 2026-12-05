package com.personalspace.sso.web;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;

import static org.assertj.core.api.Assertions.assertThat;

class PortalLoginSuccessHandlerTest {

    private final PortalLoginSuccessHandler handler = new PortalLoginSuccessHandler();
    private final TestingAuthenticationToken authentication =
            new TestingAuthenticationToken("demo_member2026", "n/a");

    @Test
    void directLoginRedirectsToSpaEntry() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(
                new MockHttpServletRequest("POST", "/login"), response, authentication);

        assertThat(response.getRedirectedUrl()).isEqualTo("/signin?continue=1");
    }

    @Test
    void directLoginCarriesSafeRedirect() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/login");
        request.setParameter("redirect", "/admin");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, authentication);

        assertThat(response.getRedirectedUrl()).isEqualTo("/signin?continue=1&redirect=%2Fadmin");
    }

    @Test
    void directLoginDropsUnsafeRedirect() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/login");
        request.setParameter("redirect", "//evil.example.com");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, authentication);

        assertThat(response.getRedirectedUrl()).isEqualTo("/signin?continue=1");
    }

    @Test
    void authorizationRequestStillResumesSavedRequest() throws Exception {
        MockHttpServletRequest authorize = new MockHttpServletRequest("GET", "/oauth2/authorize");
        authorize.setQueryString("client_id=rp-portal&state=abc");
        MockHttpSession session = (MockHttpSession) authorize.getSession();
        new HttpSessionRequestCache().saveRequest(authorize, new MockHttpServletResponse());

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/login");
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.onAuthenticationSuccess(request, response, authentication);

        assertThat(response.getRedirectedUrl()).startsWith("http://localhost/oauth2/authorize");
    }
}
