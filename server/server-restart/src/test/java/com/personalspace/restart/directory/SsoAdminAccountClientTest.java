package com.personalspace.restart.directory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.restart.error.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SsoAdminAccountClientTest {

    private static final long ID = 42L;
    private static final String ACTOR = "admin-sub";
    private static final SsoAdminAccountClient.CreateUserRequest CREATE =
            new SsoAdminAccountClient.CreateUserRequest("new-user", "新用户", "member");
    private static final SsoAdminAccountClient.UpdateUserRequest UPDATE =
            new SsoAdminAccountClient.UpdateUserRequest("新名称", "tenant_admin", "disabled");

    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Mock
    private HttpClient http;

    @Mock
    private HttpResponse<String> response;

    private SsoAdminAccountClient client;

    @BeforeEach
    void setUp() {
        client = new SsoAdminAccountClient(http, "http://127.0.0.1:9000/", "internal-secret", mapper);
    }

    @Test
    void createSendsContractAndReadsUserAndPassword() throws Exception {
        stubResponse(201, """
                {
                  "user": {
                    "id": 42,
                    "loginId": "new-user",
                    "displayName": "新用户",
                    "status": "active",
                    "roleCode": "member",
                    "joinedAt": "2026-11-26T12:00:00"
                  },
                  "password": "generated-password"
                }
                """);

        SsoAdminAccountClient.CreatedUser result = client.createUser(ACTOR, CREATE);

        assertEquals("generated-password", result.password());
        assertEquals(ID, result.user().id());
        assertEquals("new-user", result.user().loginId());
        HttpRequest request = captureRequest();
        assertEquals("POST", request.method());
        assertEquals(URI.create("http://127.0.0.1:9000/internal/admin/users"), request.uri());
        assertHeaders(request);
        assertEquals("application/json", request.headers().firstValue("Content-Type").orElseThrow());
        assertEquals(Duration.ofSeconds(10), request.timeout().orElseThrow());
        JsonNode body = mapper.readTree(requestBody(request));
        assertEquals("new-user", body.path("loginId").asText());
        assertEquals("新用户", body.path("displayName").asText());
        assertEquals("member", body.path("roleCode").asText());
        assertFalse(body.has("status"));
    }

    @Test
    void updateSendsDisplayNameRoleAndStatus() throws Exception {
        stubResponse(200, """
                {
                  "id": 42,
                  "loginId": "new-user",
                  "displayName": "新名称",
                  "status": "disabled",
                  "roleCode": "tenant_admin",
                  "joinedAt": "2026-11-26T12:00:00"
                }
                """);

        DirectoryService.DirectoryUser result = client.updateUser(ACTOR, ID, UPDATE);

        assertEquals("新名称", result.displayName());
        assertEquals("disabled", result.status());
        assertEquals("tenant_admin", result.roleCode());
        HttpRequest request = captureRequest();
        assertEquals("PUT", request.method());
        assertEquals(URI.create("http://127.0.0.1:9000/internal/admin/users/42"), request.uri());
        assertHeaders(request);
        JsonNode body = mapper.readTree(requestBody(request));
        assertEquals("新名称", body.path("displayName").asText());
        assertEquals("tenant_admin", body.path("roleCode").asText());
        assertEquals("disabled", body.path("status").asText());
        assertFalse(body.has("loginId"));
    }

    @Test
    void deleteUsesExpectedNoContentContract() throws Exception {
        when(response.statusCode()).thenReturn(204);
        when(http.send(any(HttpRequest.class),
                ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenReturn(response);

        client.deleteUser(ACTOR, ID);

        HttpRequest request = captureRequest();
        assertEquals("DELETE", request.method());
        assertEquals(URI.create("http://127.0.0.1:9000/internal/admin/users/42"), request.uri());
        assertHeaders(request);
        assertFalse(request.bodyPublisher().isPresent());
    }

    @Test
    void passwordResetReturnsOnlyGeneratedPassword() throws Exception {
        stubResponse(200, "{\"password\":\"reset-password\"}");

        SsoAdminAccountClient.PasswordReset result = client.resetPassword(ACTOR, ID);

        assertEquals("reset-password", result.password());
        HttpRequest request = captureRequest();
        assertEquals("POST", request.method());
        assertEquals(URI.create("http://127.0.0.1:9000/internal/admin/users/42/password-reset"), request.uri());
        assertHeaders(request);
        assertEquals("", requestBody(request));
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 403, 404, 409})
    void mapsSupportedSsoErrorsWithoutChangingTheirMeaning(int status) {
        stubResponse(status, "{\"code\":\"SSO_ERROR\",\"message\":\"可读错误\"}");

        ApiException error = assertThrows(ApiException.class, () -> client.deleteUser(ACTOR, ID));

        assertEquals(status, error.status().value());
        assertEquals("SSO_ERROR", error.code());
        assertEquals("可读错误", error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(ints = {500, 502, 503})
    void mapsSsoServerErrorsToGenericBadGateway(int status) {
        stubResponse(status, "{\"code\":\"DATABASE_ERROR\",\"message\":\"内部连接信息\"}");

        ApiException error = assertThrows(ApiException.class, () -> client.deleteUser(ACTOR, ID));

        assertGenericBadGateway(error);
        assertFalse(error.getMessage().contains("内部连接信息"));
    }

    @Test
    void mapsNetworkFailureToGenericBadGateway() throws Exception {
        when(http.send(any(HttpRequest.class), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenThrow(new IOException("internal network detail"));

        ApiException error = assertThrows(ApiException.class, () -> client.deleteUser(ACTOR, ID));

        assertGenericBadGateway(error);
        assertFalse(error.getMessage().contains("internal network detail"));
    }

    @Test
    void mapsReadTimeoutToGenericBadGateway() throws Exception {
        when(http.send(any(HttpRequest.class), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any()))
                .thenThrow(new HttpTimeoutException("internal timeout detail"));

        ApiException error = assertThrows(ApiException.class, () -> client.deleteUser(ACTOR, ID));

        assertGenericBadGateway(error);
        assertFalse(error.getMessage().contains("internal timeout detail"));
    }

    @Test
    void blankInternalTokenFailsBeforeAnyNetworkCall() {
        client = new SsoAdminAccountClient(http, "http://127.0.0.1:9000", " ", mapper);

        ApiException error = assertThrows(ApiException.class, () -> client.createUser(ACTOR, CREATE));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.status());
        assertEquals("SERVICE_UNAVAILABLE", error.code());
        verifyNoInteractions(http);
    }

    private void stubResponse(int status, String body) {
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        try {
            when(http.send(any(HttpRequest.class),
                    ArgumentMatchers.<HttpResponse.BodyHandler<String>>any())).thenReturn(response);
        } catch (Exception ex) {
            throw new AssertionError(ex);
        }
    }

    private HttpRequest captureRequest() throws Exception {
        ArgumentCaptor<HttpRequest> request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(request.capture(), ArgumentMatchers.<HttpResponse.BodyHandler<String>>any());
        return request.getValue();
    }

    private static void assertHeaders(HttpRequest request) {
        assertEquals("internal-secret", request.headers().firstValue("X-Internal-Token").orElseThrow());
        assertEquals(ACTOR, request.headers().firstValue("X-Actor-Subject").orElseThrow());
    }

    private static void assertGenericBadGateway(ApiException error) {
        assertEquals(HttpStatus.BAD_GATEWAY, error.status());
        assertEquals("BAD_GATEWAY", error.code());
        assertEquals("SSO 账号管理服务暂时不可用", error.getMessage());
    }

    private static String requestBody(HttpRequest request) throws Exception {
        HttpRequest.BodyPublisher publisher = request.bodyPublisher().orElseThrow();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        CompletableFuture<String> result = new CompletableFuture<>();
        publisher.subscribe(new Flow.Subscriber<>() {
            @Override
            public void onSubscribe(Flow.Subscription subscription) {
                subscription.request(Long.MAX_VALUE);
            }

            @Override
            public void onNext(ByteBuffer item) {
                byte[] bytes = new byte[item.remaining()];
                item.get(bytes);
                output.writeBytes(bytes);
            }

            @Override
            public void onError(Throwable throwable) {
                result.completeExceptionally(throwable);
            }

            @Override
            public void onComplete() {
                result.complete(output.toString(StandardCharsets.UTF_8));
            }
        });
        return result.get(1, TimeUnit.SECONDS);
    }
}
