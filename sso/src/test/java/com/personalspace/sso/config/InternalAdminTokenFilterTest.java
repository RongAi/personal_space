package com.personalspace.sso.config;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.only;
import static org.mockito.Mockito.verify;

class InternalAdminTokenFilterTest {

    @Test
    void rejectsMissingToken() throws Exception {
        InternalAdminTokenFilter filter = new InternalAdminTokenFilter("secret-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(new MockHttpServletRequest("POST", "/internal/admin/users"), response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        verify(chain, never()).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rejectsWrongTokenWithoutLoggingIt() throws Exception {
        InternalAdminTokenFilter filter = new InternalAdminTokenFilter("secret-token");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/internal/admin/users");
        request.addHeader(InternalAdminTokenFilter.TOKEN_HEADER, "wrong-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).doesNotContain("wrong-token");
        verify(chain, never()).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void acceptsExactTokenAndClearsSecurityContext() throws Exception {
        InternalAdminTokenFilter filter = new InternalAdminTokenFilter("secret-token");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/internal/admin/users");
        request.addHeader(InternalAdminTokenFilter.TOKEN_HEADER, "secret-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        verify(chain, only()).doFilter(request, response);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void emptyServerConfigurationRejectsEveryRequest() throws Exception {
        InternalAdminTokenFilter filter = new InternalAdminTokenFilter("");
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/internal/admin/users");
        request.addHeader(InternalAdminTokenFilter.TOKEN_HEADER, "");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, mock(FilterChain.class));

        assertThat(response.getStatus()).isEqualTo(401);
    }
}
