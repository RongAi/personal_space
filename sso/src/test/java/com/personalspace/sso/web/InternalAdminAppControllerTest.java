package com.personalspace.sso.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalspace.sso.rbac.RbacAppService;
import com.personalspace.sso.rbac.RbacException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class InternalAdminAppControllerTest {

    private RbacAppService apps;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        apps = mock(RbacAppService.class);
        mvc = MockMvcBuilders.standaloneSetup(new InternalAdminAppController(apps))
                .setControllerAdvice(new InternalAdminRbacExceptionHandler())
                .build();
    }

    @Test
    void listReturnsPage() throws Exception {
        when(apps.list(isNull(), isNull(), isNull(), anyInt(), anyInt()))
                .thenReturn(new RbacAppService.AppPage(List.of(), 0, 1, 20));

        mvc.perform(get("/internal/admin/apps"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.page").value(1));
    }

    @Test
    void createReturnsSecretWithoutCaching() throws Exception {
        RbacAppService.AppView view = new RbacAppService.AppView(
                "demo", "demo", "演示应用", "", "WEB", "confidential", true, "S256",
                List.of("authorization_code"), "client_secret_basic", "active",
                List.of("https://demo.example.com/callback"), List.of(), List.of(),
                List.of("openid"), null, 1, true, null, null);
        when(apps.create(any(), any())).thenReturn(new RbacAppService.CreatedApp(view, "secret-once"));

        mvc.perform(post("/internal/admin/apps")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new ObjectMapper().writeValueAsString(java.util.Map.of(
                                "appCode", "demo", "clientName", "演示应用"))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.clientSecret").value("secret-once"));
    }

    @Test
    void mapsRbacExceptionToStandardError() throws Exception {
        when(apps.create(any(), any())).thenThrow(
                RbacException.conflict("APP_EXISTS", "应用编码或 clientId 已存在"));

        mvc.perform(post("/internal/admin/apps")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("APP_EXISTS"))
                .andExpect(jsonPath("$.message").value("应用编码或 clientId 已存在"));
    }

    @Test
    void unknownAppReturnsNotFound() throws Exception {
        when(apps.get(anyString())).thenThrow(RbacException.notFound("应用不存在"));

        mvc.perform(get("/internal/admin/apps/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
