package com.personalspace.sso.rbac;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RbacCodesTest {

    @Test
    void normalizesCodes() {
        assertEquals("rp-portal", RbacCodes.code("  RP-Portal ", "appCode"));
        assertEquals("client.with.dots", RbacCodes.clientId("Client.With.Dots"));
        assertEquals("openid", RbacCodes.scope(" OPENID "));
    }

    @Test
    void rejectsInvalidCodes() {
        assertThrows(RbacException.class, () -> RbacCodes.code("Bad Code", "appCode"));
        assertThrows(RbacException.class, () -> RbacCodes.code("", "appCode"));
        assertThrows(RbacException.class, () -> RbacCodes.clientId("client id"));
        assertThrows(RbacException.class, () -> RbacCodes.scope("scope with space"));
    }

    @Test
    void acceptsHttpsAndPrivateHttp() {
        assertEquals("https://portal.example.com/callback",
                RbacCodes.absoluteUri("https://portal.example.com/callback", "回调地址", false));
        assertDoesNotThrow(() -> RbacCodes.absoluteUri("http://localhost:5173/callback", "回调地址", false));
        assertDoesNotThrow(() -> RbacCodes.absoluteUri("http://10.0.0.10/callback", "回调地址", false));
    }

    @Test
    void rejectsUnsafeRedirectUris() {
        assertThrows(RbacException.class,
                () -> RbacCodes.absoluteUri("http://portal.example.com/callback", "回调地址", false));
        assertThrows(RbacException.class,
                () -> RbacCodes.absoluteUri("https://portal.example.com/*", "回调地址", false));
        assertThrows(RbacException.class,
                () -> RbacCodes.absoluteUri("https://portal.example.com/cb#frag", "回调地址", false));
        assertThrows(RbacException.class,
                () -> RbacCodes.absoluteUri("javascript:alert(1)", "回调地址", false));
        assertThrows(RbacException.class,
                () -> RbacCodes.absoluteUri("https://portal.example.com/with/path", "允许来源", true));
    }

    @Test
    void hashesEndpointsDeterministically() {
        String hash = RbacAppService.sha256("https://portal.example.com/callback");
        assertEquals(64, hash.length());
        assertEquals(hash, RbacAppService.sha256("https://portal.example.com/callback"));
    }
}
