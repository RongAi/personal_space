package com.personalspace.restart.directory;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.restart.error.ApiException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Component
public class SsoAdminAccountClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);
    private static final String USERS_PATH = "/internal/admin/users";

    private final HttpClient http;
    private final ObjectMapper mapper;
    private final String baseUrl;
    private final String internalToken;

    @Autowired
    public SsoAdminAccountClient(
            @Value("${restart.sso.admin.base-url}") String baseUrl,
            @Value("${restart.sso.admin.internal-token:}") String internalToken,
            ObjectMapper mapper) {
        this(HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build(), baseUrl, internalToken, mapper);
    }

    SsoAdminAccountClient(HttpClient http, String baseUrl, String internalToken, ObjectMapper mapper) {
        this.http = http;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.internalToken = internalToken == null ? "" : internalToken;
        this.mapper = mapper;
    }

    public CreatedUser createUser(String actorSubject, CreateUserRequest input) {
        HttpRequest request = request(USERS_PATH, actorSubject)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json(input), StandardCharsets.UTF_8))
                .build();
        return send(request, HttpStatus.CREATED, CreatedUser.class);
    }

    public DirectoryService.DirectoryUser updateUser(String actorSubject, long id, UpdateUserRequest input) {
        HttpRequest request = request(USERS_PATH + "/" + id, actorSubject)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json(input), StandardCharsets.UTF_8))
                .build();
        return send(request, HttpStatus.OK, DirectoryService.DirectoryUser.class);
    }

    public void deleteUser(String actorSubject, long id) {
        HttpRequest request = request(USERS_PATH + "/" + id, actorSubject)
                .DELETE()
                .build();
        send(request, HttpStatus.NO_CONTENT, null);
    }

    public PasswordReset resetPassword(String actorSubject, long id) {
        HttpRequest request = request(USERS_PATH + "/" + id + "/password-reset", actorSubject)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        return send(request, HttpStatus.OK, PasswordReset.class);
    }

    private HttpRequest.Builder request(String path, String actorSubject) {
        requireConfigured();
        return HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(READ_TIMEOUT)
                .header("X-Internal-Token", internalToken)
                .header("X-Actor-Subject", actorSubject)
                .header("Accept", "application/json");
    }

    private void requireConfigured() {
        if (internalToken.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "SSO 账号管理服务未配置，暂时不可用");
        }
    }

    private String json(Object body) {
        try {
            return mapper.writeValueAsString(body);
        } catch (JsonProcessingException ex) {
            throw badGateway();
        }
    }

    private <T> T send(HttpRequest request, HttpStatus expectedStatus, Class<T> responseType) {
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            HttpStatus status = HttpStatus.resolve(response.statusCode());
            if (status != expectedStatus) {
                throw mapError(response.statusCode(), response.body());
            }
            if (responseType == null) {
                return null;
            }
            return mapper.readValue(response.body(), responseType);
        } catch (IOException ex) {
            throw badGateway();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw badGateway();
        }
    }

    private ApiException mapError(int statusCode, String body) throws JsonProcessingException {
        HttpStatus status = HttpStatus.resolve(statusCode);
        if (status == HttpStatus.BAD_REQUEST || status == HttpStatus.FORBIDDEN
                || status == HttpStatus.NOT_FOUND || status == HttpStatus.CONFLICT) {
            ErrorResponse error = mapper.readValue(body, ErrorResponse.class);
            String defaultCode = status.name();
            String code = error.code() == null || error.code().isBlank() ? defaultCode : error.code();
            String message = error.message() == null || error.message().isBlank()
                    ? "SSO 账号管理请求失败" : error.message();
            return new ApiException(status, code, message);
        }
        return badGateway();
    }

    private static ApiException badGateway() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "BAD_GATEWAY", "SSO 账号管理服务暂时不可用");
    }

    public record CreateUserRequest(String loginId, String displayName, String roleCode) {
    }

    public record UpdateUserRequest(String displayName, String roleCode, String status) {
    }

    public record CreatedUser(DirectoryService.DirectoryUser user, String password) {
    }

    public record PasswordReset(String password) {
    }

    private record ErrorResponse(String code, String message) {
    }
}
