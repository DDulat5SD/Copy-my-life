package com.copymylife.copymylife.service;

import com.copymylife.copymylife.config.ClientAddress;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// SEC-01: the limiter's windows and memory bound, and which client address is trusted.
class RequestRateLimiterTest {

    private static final class MovableClock extends Clock {
        private Instant now = Instant.parse("2026-11-29T10:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void aKeyIsRefusedAfterItsLimitAndAllowedAgainWhenItsWindowEnds() {
        MovableClock clock = new MovableClock();
        RequestRateLimiter limiter = new RequestRateLimiter(clock);

        for (int i = 0; i < 3; i++) {
            assertTrue(limiter.tryAcquire("k", 3, Duration.ofMinutes(5)).isEmpty());
        }
        OptionalLong wait = limiter.tryAcquire("k", 3, Duration.ofMinutes(5));
        assertEquals(300, wait.orElseThrow());
        assertTrue(limiter.tryAcquire("other", 3, Duration.ofMinutes(5)).isEmpty(), "keys are counted apart");

        clock.advance(Duration.ofMinutes(4));
        assertEquals(60, limiter.blockedFor("k", 3).orElseThrow());
        clock.advance(Duration.ofMinutes(1));
        assertTrue(limiter.blockedFor("k", 3).isEmpty(), "never locked for good");
        assertTrue(limiter.tryAcquire("k", 3, Duration.ofMinutes(5)).isEmpty());
    }

    @Test
    void forgettingAKeyStartsItAgain() {
        RequestRateLimiter limiter = new RequestRateLimiter(new MovableClock());
        limiter.tryAcquire("k", 1, Duration.ofMinutes(5));
        assertTrue(limiter.blockedFor("k", 1).isPresent());
        limiter.forget("k");
        assertTrue(limiter.blockedFor("k", 1).isEmpty());
    }

    @Test
    void memoryStaysBounded() {
        MovableClock clock = new MovableClock();
        RequestRateLimiter limiter = new RequestRateLimiter(clock);
        for (int i = 0; i < RequestRateLimiter.MAX_KEYS + 500; i++) {
            limiter.tryAcquire("key" + i, 5, Duration.ofMinutes(5));
        }
        assertTrue(limiter.size() <= RequestRateLimiter.MAX_KEYS, String.valueOf(limiter.size()));
    }

    @Test
    void onlyTheAddressTheProxyAppendedIsTrusted() {
        MockHttpServletRequest proxied = new MockHttpServletRequest();
        proxied.setRemoteAddr("100.64.0.7");
        proxied.addHeader("X-Forwarded-For", "6.6.6.6, 203.0.113.9");
        assertEquals("203.0.113.9", ClientAddress.of(proxied), "the right-hand end, not what the client wrote");

        MockHttpServletRequest twoHops = new MockHttpServletRequest();
        twoHops.setRemoteAddr("10.0.0.2");
        twoHops.addHeader("X-Forwarded-For", "203.0.113.9, 10.0.0.1");
        assertEquals("203.0.113.9", ClientAddress.of(twoHops), "private hops are skipped");

        MockHttpServletRequest direct = new MockHttpServletRequest();
        direct.setRemoteAddr("198.51.100.4");
        direct.addHeader("X-Forwarded-For", "1.2.3.4");
        assertEquals("198.51.100.4", ClientAddress.of(direct), "a public caller cannot choose its address");

        MockHttpServletRequest garbage = new MockHttpServletRequest();
        garbage.setRemoteAddr("10.0.0.2");
        garbage.addHeader("X-Forwarded-For", "not-an-address");
        assertEquals("10.0.0.2", ClientAddress.of(garbage));

        assertTrue(ClientAddress.isInternal("172.16.4.1"));
        assertTrue(ClientAddress.isInternal("100.127.0.1"));
        assertFalse(ClientAddress.isInternal("100.128.0.1"));
        assertFalse(ClientAddress.isInternal("172.32.0.1"));
        assertTrue(ClientAddress.isLoopback("127.0.0.1"));
    }
}
