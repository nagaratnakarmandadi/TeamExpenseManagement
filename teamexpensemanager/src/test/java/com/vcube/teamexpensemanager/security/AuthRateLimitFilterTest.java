package com.vcube.teamexpensemanager.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.FilterChain;

class AuthRateLimitFilterTest {

    @Test
    void enforcesWindowAndResetsAfterExpiry() throws Exception {
        Instant[] now = new Instant[] { Instant.parse("2026-12-01T10:00:00Z") };
        Clock mutableClock = new Clock() {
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
                return now[0];
            }
        };

        AuthRateLimitFilter filter = new AuthRateLimitFilter(true, 2, 60, mutableClock);
        FilterChain chain = mock(FilterChain.class);

        for (int i = 0; i < 2; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/auth/login");
            req.addHeader("X-Forwarded-For", "203.0.113.10");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, chain);
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("POST", "/api/auth/login");
        blockedReq.addHeader("X-Forwarded-For", "203.0.113.10");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, chain);

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader("Retry-After")).isNotBlank();
        assertThat(blockedRes.getContentAsString()).contains("Too Many Requests");

        // Advance past window -> requests allowed again
        now[0] = now[0].plusSeconds(61);
        MockHttpServletRequest allowedAfterWindow = new MockHttpServletRequest("POST", "/api/auth/login");
        allowedAfterWindow.addHeader("X-Forwarded-For", "203.0.113.10");
        MockHttpServletResponse allowedRes = new MockHttpServletResponse();
        filter.doFilter(allowedAfterWindow, allowedRes, chain);

        assertThat(allowedRes.getStatus()).isEqualTo(200);
        verify(chain, times(3)).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
    }
}
