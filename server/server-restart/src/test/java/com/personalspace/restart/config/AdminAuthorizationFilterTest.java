package com.personalspace.restart.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.restart.directory.DirectoryService;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminAuthorizationFilterTest {

    private final ObjectMapper mapper = new ObjectMapper();

    @Mock
    private DirectoryService directory;

    @Mock
    private FilterChain chain;

    private AdminAuthorizationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new AdminAuthorizationFilter(directory, mapper);
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsMemberWithoutAdminRole() throws Exception {
        authenticate("member-sub");
        when(directory.isAdmin("member-sub")).thenReturn(false);
        MockHttpServletRequest request = adminRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(403, response.getStatus());
        assertEquals("ADMIN_REQUIRED", mapper.readTree(response.getContentAsString()).get("code").asText());
        verifyNoInteractions(chain);
    }

    @Test
    void allowsActiveMemberWhenRbacEnforced() throws Exception {
        filter = new AdminAuthorizationFilter(directory, mapper, true);
        authenticate("member-sub");
        when(directory.findActiveMember("member-sub")).thenReturn(java.util.Optional.of(
                new DirectoryService.Member("member-sub", "member", "普通成员", "member", "active")));
        MockHttpServletRequest request = adminRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        verify(chain).doFilter(request, response);
    }

    @Test
    void allowsCurrentTenantAdmin() throws Exception {
        authenticate("admin-sub");
        when(directory.isAdmin("admin-sub")).thenReturn(true);
        MockHttpServletRequest request = adminRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        verify(chain).doFilter(request, response);
    }

    @Test
    void leavesUnauthenticatedRequestToResourceServer() throws Exception {
        MockHttpServletRequest request = adminRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verifyNoInteractions(directory);
    }

    private static MockHttpServletRequest adminRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/restart/admin/contents");
        return request;
    }

    private static void authenticate(String subject) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(subject)
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(jwt, null, List.of()));
    }
}
