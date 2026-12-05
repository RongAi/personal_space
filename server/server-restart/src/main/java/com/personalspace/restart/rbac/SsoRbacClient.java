package com.personalspace.restart.rbac;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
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

/** 调用 SSO 内部管理 API 的轻量代理；所有写操作仍由 SSO 事务完成。 */
@Component
public class SsoRbacClient {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

    private final HttpClient http;
    private final ObjectMapper mapper;
    private final String baseUrl;
    private final String internalToken;

    @Autowired
    public SsoRbacClient(
            @Value("${restart.sso.admin.base-url}") String baseUrl,
            @Value("${restart.sso.admin.internal-token:}") String internalToken,
            ObjectMapper mapper) {
        this(HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build(), baseUrl, internalToken, mapper);
    }

    SsoRbacClient(HttpClient http, String baseUrl, String internalToken, ObjectMapper mapper) {
        this.http = http;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.internalToken = internalToken == null ? "" : internalToken;
        this.mapper = mapper;
    }

    public JsonNode get(String path) {
        return exchange(request(path, null).GET().build(), HttpStatus.OK);
    }

    public JsonNode post(String path, Object body, String actor) {
        return exchange(request(path, actor)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json(body), StandardCharsets.UTF_8))
                .build(), HttpStatus.OK, HttpStatus.CREATED);
    }

    public JsonNode post(String path, String actor) {
        return exchange(request(path, actor)
                .POST(HttpRequest.BodyPublishers.noBody())
                .build(), HttpStatus.OK, HttpStatus.CREATED);
    }

    public JsonNode put(String path, Object body, String actor) {
        return exchange(request(path, actor)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(json(body), StandardCharsets.UTF_8))
                .build(), HttpStatus.OK);
    }

    public void delete(String path, String actor) {
        exchange(request(path, actor).DELETE().build(), HttpStatus.NO_CONTENT, HttpStatus.OK);
    }

    private HttpRequest.Builder request(String path, String actor) {
        requireConfigured();
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(READ_TIMEOUT)
                .header("X-Internal-Token", internalToken)
                .header("Accept", "application/json");
        if (actor != null && !actor.isBlank()) {
            builder.header("X-Actor-Subject", actor);
        }
        return builder;
    }

    private void requireConfigured() {
        if (internalToken.isBlank()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "SSO 权限管理服务未配置，暂时不可用");
        }
    }

    private String json(Object body) {
        if (body == null) {
            return "{}";
        }
        try {
            return mapper.writeValueAsString(body);
        } catch (JsonProcessingException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_BODY", "请求内容无法序列化");
        }
    }

    private JsonNode exchange(HttpRequest request, HttpStatus... expected) {
        try {
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            for (HttpStatus status : expected) {
                if (status.value() == response.statusCode()) {
                    return response.body() == null || response.body().isBlank()
                            ? null
                            : mapper.readTree(response.body());
                }
            }
            throw mapError(response.statusCode(), response.body());
        } catch (IOException ex) {
            throw upstreamError();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw upstreamError();
        }
    }

    private ApiException mapError(int statusCode, String body) {
        HttpStatus status = HttpStatus.resolve(statusCode);
        if (status == HttpStatus.BAD_REQUEST || status == HttpStatus.FORBIDDEN
                || status == HttpStatus.NOT_FOUND || status == HttpStatus.CONFLICT) {
            String code = status.name();
            String message = "SSO 权限管理请求失败";
            try {
                JsonNode node = mapper.readTree(body == null ? "{}" : body);
                if (node.hasNonNull("code")) {
                    code = node.get("code").asText();
                }
                if (node.hasNonNull("message")) {
                    message = node.get("message").asText();
                }
            } catch (JsonProcessingException ignored) {
                // 保留默认文案
            }
            return new ApiException(status, code, message);
        }
        return upstreamError();
    }

    private static ApiException upstreamError() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "SSO_UPSTREAM_ERROR", "SSO 权限管理服务暂时不可用");
    }
}
