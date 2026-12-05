package com.personalspace.sso.web;

import com.personalspace.sso.account.ManagedAccountService;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InternalAdminAccountControllerTest {

    private final ManagedAccountService accounts = mock(ManagedAccountService.class);
    private final InternalAdminAccountController controller = new InternalAdminAccountController(accounts);

    @Test
    void createPasswordResponseIsNotCacheable() {
        ManagedAccountService.ManagedUser user = new ManagedAccountService.ManagedUser(
                1L, "new_user", "新用户", "active", "member", LocalDateTime.now());
        when(accounts.create("admin", "new_user", "新用户", "member"))
                .thenReturn(new ManagedAccountService.CreatedUser(user, "Abc23#$"));

        ResponseEntity<ManagedAccountService.CreatedUser> response = controller.create(
                "admin", new InternalAdminAccountController.CreateRequest("new_user", "新用户", "member"));

        assertThat(response.getStatusCode().value()).isEqualTo(201);
        assertThat(response.getHeaders().getFirst("Cache-Control")).contains("no-store");
        assertThat(response.getBody()).isNotNull();
    }

    @Test
    void resetPasswordResponseIsNotCacheable() {
        when(accounts.resetPassword("admin", 1)).thenReturn("Abc23#$");

        ResponseEntity<Map<String, String>> response = controller.resetPassword("admin", 1);

        assertThat(response.getHeaders().getFirst("Cache-Control")).contains("no-store");
        assertThat(response.getBody()).containsEntry("password", "Abc23#$");
    }
}
