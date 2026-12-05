package com.personalspace.restart.rbac;

import com.personalspace.restart.directory.DirectoryService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PermissionResolverTest {

    @Test
    void wildcardSegmentsMatch() {
        assertTrue(PermissionResolver.matches("rp-portal:*:*", "rp-portal:task:create"));
        assertTrue(PermissionResolver.matches("*:*:read", "rp-portal:content:read"));
        assertTrue(PermissionResolver.matches("rp-portal:task:read", "rp-portal:task:read"));
        assertFalse(PermissionResolver.matches("rp-portal:task:read", "rp-portal:task:update"));
        assertFalse(PermissionResolver.matches("sso:app:read", "rp-portal:app:read"));
    }

    @Test
    void hasHonoursDenyByDefault() {
        PermissionResolver.PermissionSnapshot empty = snapshot(List.of());
        assertFalse(PermissionResolver.has(empty, "rp-portal:task:read"));

        PermissionResolver.PermissionSnapshot reader = snapshot(List.of("*:*:read"));
        assertTrue(PermissionResolver.has(reader, "rp-portal:task:read"));
        assertFalse(PermissionResolver.has(reader, "rp-portal:task:create"));

        PermissionResolver.PermissionSnapshot admin = snapshot(List.of("*:*:*"));
        assertTrue(PermissionResolver.has(admin, "sso:app:delete"));
        assertTrue(PermissionResolver.has(admin, null));
    }

    @Test
    void nonMemberResolvesToEmptySnapshot() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        DirectoryService directory = mock(DirectoryService.class);
        when(directory.reader()).thenReturn(jdbc);
        when(directory.findActiveMember("ghost")).thenReturn(Optional.empty());

        PermissionResolver resolver = new PermissionResolver(jdbc, directory);
        PermissionResolver.PermissionSnapshot snapshot = resolver.resolve("ghost");

        assertEquals(List.of(), snapshot.roles());
        assertEquals(List.of(), snapshot.permissions());
        assertFalse(snapshot.admin());
    }

    private static PermissionResolver.PermissionSnapshot snapshot(List<String> permissions) {
        return new PermissionResolver.PermissionSnapshot(
                "user-1", List.of(), permissions, List.of(), List.of(), List.of(), 1);
    }
}
