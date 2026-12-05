package com.personalspace.sso.web;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class RegistrationRateLimiterTest {

    @Test
    void allowsFivePostsPerIpAndResetsAfterTenMinutes() {
        MutableClock clock = new MutableClock();
        RegistrationRateLimiter limiter = new RegistrationRateLimiter(clock);
        MockHttpServletRequest request = request("192.0.2.10");

        for (int attempt = 1; attempt <= 5; attempt++) {
            assertThat(limiter.tryAcquire(request)).as("attempt %s", attempt).isTrue();
        }
        assertThat(limiter.tryAcquire(request)).isFalse();
        assertThat(limiter.tryAcquire(request("192.0.2.11"))).isTrue();

        clock.advance(Duration.ofMinutes(10));
        assertThat(limiter.tryAcquire(request)).isTrue();
    }

    @Test
    void trustsOnlyFirstForwardedAddressWhenRemoteIsLoopback() {
        MockHttpServletRequest loopback = request("127.0.0.1");
        loopback.addHeader("X-Forwarded-For", "198.51.100.8, 10.0.0.1");
        assertThat(RegistrationRateLimiter.resolveClientIp(loopback)).isEqualTo("198.51.100.8");

        MockHttpServletRequest ipv6Loopback = request("::1");
        ipv6Loopback.addHeader("X-Forwarded-For", "198.51.100.9");
        assertThat(RegistrationRateLimiter.resolveClientIp(ipv6Loopback)).isEqualTo("198.51.100.9");

        MockHttpServletRequest direct = request("192.0.2.10");
        direct.addHeader("X-Forwarded-For", "198.51.100.8");
        assertThat(RegistrationRateLimiter.resolveClientIp(direct)).isEqualTo("192.0.2.10");
    }

    private static MockHttpServletRequest request(String remoteAddr) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/register");
        request.setRemoteAddr(remoteAddr);
        return request;
    }

    private static final class MutableClock extends Clock {
        private Instant instant = Instant.parse("2026-11-24T00:00:00Z");

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
