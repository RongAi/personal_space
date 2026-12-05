package com.personalspace.restart.rbac;

import com.personalspace.restart.error.ApiException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.method.HandlerMethod;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PermissionInterceptorTest {

    private final PermissionResolver resolver = mock(PermissionResolver.class);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void allowsWhenPermissionGranted() throws Exception {
        authenticate("user-1");
        when(resolver.resolve("user-1")).thenReturn(snapshot(List.of("sso:app:read")));

        PermissionInterceptor interceptor = new PermissionInterceptor(resolver, true);
        assertTrue(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), handler()));
    }

    @Test
    void deniesWhenEnforcedAndPermissionMissing() throws Exception {
        authenticate("user-1");
        when(resolver.resolve("user-1")).thenReturn(snapshot(List.of()));

        PermissionInterceptor interceptor = new PermissionInterceptor(resolver, true);
        ApiException ex = assertThrows(ApiException.class,
                () -> interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), handler()));

        assertEquals("PERMISSION_DENIED", ex.code());
        assertEquals(List.of("sso:app:read"), ex.details().get("missingPermissions"));
    }

    @Test
    void shadowModeOnlyLogs() throws Exception {
        authenticate("user-1");
        when(resolver.resolve("user-1")).thenReturn(snapshot(List.of()));

        PermissionInterceptor interceptor = new PermissionInterceptor(resolver, false);
        assertTrue(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), handler()));
    }

    private static void authenticate(String subject) {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none")
                .subject(subject).claim("tid", "t_personal").build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));
    }

    private static HandlerMethod handler() throws NoSuchMethodException {
        return new HandlerMethod(new SampleController(),
                SampleController.class.getMethod("read"));
    }

    private static PermissionResolver.PermissionSnapshot snapshot(List<String> permissions) {
        return new PermissionResolver.PermissionSnapshot(
                "user-1", List.of("app_admin"), permissions, List.of(), List.of(), List.of(), 1);
    }

    static class SampleController {
        @RequirePermission("sso:app:read")
        public void read() {
        }
    }
}
