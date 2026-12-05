package com.personalspace.restart.service;

import com.personalspace.restart.directory.DirectoryService;
import com.personalspace.restart.directory.SsoAdminAccountClient;
import com.personalspace.restart.error.ApiException;
import com.personalspace.restart.repository.ContentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    private static final long ID = 42L;
    private static final Actor USER = new Actor("user-sub", "user", false);
    private static final Actor ADMIN = new Actor("admin-sub", "admin", true);
    private static final SsoAdminAccountClient.CreateUserRequest CREATE =
            new SsoAdminAccountClient.CreateUserRequest("new-user", "新用户", "member");
    private static final SsoAdminAccountClient.UpdateUserRequest UPDATE =
            new SsoAdminAccountClient.UpdateUserRequest("新名称", "tenant_admin", "disabled");

    @Mock
    private DirectoryService directory;

    @Mock
    private ContentRepository contents;

    @Mock
    private SsoAdminAccountClient ssoAccounts;

    private AdminService admin;

    @BeforeEach
    void setUp() {
        admin = new AdminService(directory, contents, ssoAccounts);
    }

    @Test
    void everyWriteRejectsActorWithoutSubjectBeforeCallingSso() {
        Actor anonymous = new Actor("", "", false);
        ApiException create = assertThrows(ApiException.class, () -> admin.createUser(anonymous, CREATE));
        ApiException update = assertThrows(ApiException.class, () -> admin.updateUser(anonymous, ID, UPDATE));
        ApiException delete = assertThrows(ApiException.class, () -> admin.deleteUser(anonymous, ID));
        ApiException reset = assertThrows(ApiException.class, () -> admin.resetPassword(anonymous, ID));

        assertEquals(HttpStatus.FORBIDDEN, create.status());
        assertEquals(HttpStatus.FORBIDDEN, update.status());
        assertEquals(HttpStatus.FORBIDDEN, delete.status());
        assertEquals(HttpStatus.FORBIDDEN, reset.status());
        verifyNoInteractions(ssoAccounts);
    }

    @Test
    void createUserUsesAdminSubjectAndReturnsGeneratedPassword() {
        SsoAdminAccountClient.CreatedUser expected = new SsoAdminAccountClient.CreatedUser(user(), "generated");
        when(ssoAccounts.createUser(ADMIN.subject(), CREATE)).thenReturn(expected);

        SsoAdminAccountClient.CreatedUser result = admin.createUser(ADMIN, CREATE);

        assertSame(expected, result);
        verify(ssoAccounts).createUser(ADMIN.subject(), CREATE);
    }

    @Test
    void updateUserUsesAdminSubjectAndRequestedId() {
        DirectoryService.DirectoryUser expected = user();
        when(ssoAccounts.updateUser(ADMIN.subject(), ID, UPDATE)).thenReturn(expected);

        DirectoryService.DirectoryUser result = admin.updateUser(ADMIN, ID, UPDATE);

        assertSame(expected, result);
        verify(ssoAccounts).updateUser(ADMIN.subject(), ID, UPDATE);
    }

    @Test
    void deleteUserUsesAdminSubjectAndRequestedId() {
        admin.deleteUser(ADMIN, ID);

        verify(ssoAccounts).deleteUser(ADMIN.subject(), ID);
    }

    @Test
    void resetPasswordUsesAdminSubjectAndRequestedId() {
        SsoAdminAccountClient.PasswordReset expected = new SsoAdminAccountClient.PasswordReset("new-password");
        when(ssoAccounts.resetPassword(ADMIN.subject(), ID)).thenReturn(expected);

        SsoAdminAccountClient.PasswordReset result = admin.resetPassword(ADMIN, ID);

        assertSame(expected, result);
        verify(ssoAccounts).resetPassword(ADMIN.subject(), ID);
    }

    private static DirectoryService.DirectoryUser user() {
        return new DirectoryService.DirectoryUser(ID, "new-user", "新用户", "active", "member",
                LocalDateTime.of(2026, 11, 26, 12, 0));
    }
}
