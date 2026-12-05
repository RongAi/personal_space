package com.personalspace.restart.service;

import com.personalspace.restart.directory.DirectoryService;
import com.personalspace.restart.error.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ActorFactoryTest {

    @Mock
    private DirectoryService directory;

    @InjectMocks
    private ActorFactory actors;

    @Test
    void createsAdminFromCurrentDirectoryMembership() {
        Jwt jwt = jwt("admin-sub");
        when(directory.findActiveMember("admin-sub")).thenReturn(Optional.of(
                new DirectoryService.Member(
                        "admin-sub", "directory-admin", "管理员", "tenant_admin", "active")));

        Actor actor = actors.admin(jwt);

        assertEquals("admin-sub", actor.subject());
        assertEquals("directory-admin", actor.username());
        assertTrue(actor.admin());
    }

    @Test
    void rejectsOrdinaryActiveMember() {
        Jwt jwt = jwt("member-sub");
        when(directory.findActiveMember("member-sub")).thenReturn(Optional.of(
                new DirectoryService.Member(
                        "member-sub", "member", "成员", "member", "active")));

        ApiException error = assertThrows(ApiException.class, () -> actors.admin(jwt));

        assertEquals(HttpStatus.FORBIDDEN, error.status());
        assertEquals("FORBIDDEN", error.code());
    }

    @Test
    void rejectsSubjectWithoutActiveMembership() {
        Jwt jwt = jwt("unknown-sub");
        when(directory.findActiveMember("unknown-sub")).thenReturn(Optional.empty());

        ApiException error = assertThrows(ApiException.class, () -> actors.admin(jwt));

        assertEquals(HttpStatus.FORBIDDEN, error.status());
        assertEquals("FORBIDDEN", error.code());
    }

    @Test
    void doesNotTrustAdminClaimFromJwt() {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("member-sub")
                .claim("preferred_username", "claimed-admin")
                .claim("role", "tenant_admin")
                .build();
        when(directory.findActiveMember("member-sub")).thenReturn(Optional.of(
                new DirectoryService.Member(
                        "member-sub", "real-member", "成员", "member", "active")));

        ApiException error = assertThrows(ApiException.class, () -> actors.admin(jwt));

        assertEquals(HttpStatus.FORBIDDEN, error.status());
        assertFalse(error.getMessage().isBlank());
    }

    private static Jwt jwt(String subject) {
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject(subject)
                .claim("preferred_username", "jwt-name")
                .build();
    }
}
