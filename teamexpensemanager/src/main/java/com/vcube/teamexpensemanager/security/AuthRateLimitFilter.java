package com.vcube.teamexpensemanager.security;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Fixed-window IP rate limiter protecting public authentication endpoints
 * (/api/auth/login, /api/auth/register, /api/auth/refresh) against brute-force abuse.
 */
@Component
public class AuthRateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> PROTECTED_PATHS = Set.of(
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/refresh",
            "/api/auth/oauth/google"
    );

    private static final int MAX_TRACKED_KEYS = 10_000;

    private final boolean enabled;
    private final int maxRequests;
    private final long windowSeconds;
    private final Clock clock;
    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    @Autowired
    public AuthRateLimitFilter(
            @Value("${app.rate-limit.enabled:true}") boolean enabled,
            @Value("${app.rate-limit.auth.max-requests:30}") int maxRequests,
            @Value("${app.rate-limit.auth.window-seconds:60}") long windowSeconds) {
        this(enabled, maxRequests, windowSeconds, Clock.systemUTC());
    }

    AuthRateLimitFilter(boolean enabled, int maxRequests, long windowSeconds, Clock clock) {
        this.enabled = enabled;
        this.maxRequests = Math.max(1, maxRequests);
        this.windowSeconds = Math.max(1L, windowSeconds);
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!enabled) {
            return true;
        }
        if (!"POST".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String path = request.getRequestURI();
        return path == null || !PROTECTED_PATHS.contains(path);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String clientIp = resolveClientIp(request);
        String key = clientIp + ":" + request.getRequestURI();
        long nowEpochSec = clock.instant().getEpochSecond();

        if (counters.size() > MAX_TRACKED_KEYS) {
            counters.entrySet().removeIf(e -> nowEpochSec - e.getValue().windowStartEpochSec >= windowSeconds * 2);
        }

        WindowCounter counter = counters.computeIfAbsent(key, k -> new WindowCounter(nowEpochSec));
        RateDecision decision = counter.tryConsume(nowEpochSec, windowSeconds, maxRequests);

        response.setHeader("X-RateLimit-Limit", String.valueOf(maxRequests));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));

        if (!decision.allowed()) {
            response.setStatus(429);
            response.setHeader("Retry-After", String.valueOf(decision.retryAfterSeconds()));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("""
                    {"timestamp":"%s","status":429,"error":"Too Many Requests","message":"Too many authentication attempts. Please retry in %d seconds.","path":"%s"}
                    """.formatted(
                    Instant.ofEpochSecond(nowEpochSec).toString(),
                    decision.retryAfterSeconds(),
                    escapeJson(request.getRequestURI())
            ).trim());
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static String resolveClientIp(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        if (forwardedFor != null && !forwardedFor.isBlank()) {
            String firstHop = forwardedFor.split(",")[0].trim();
            if (!firstHop.isBlank()) {
                return firstHop;
            }
        }
        String remoteAddr = request.getRemoteAddr();
        return remoteAddr != null && !remoteAddr.isBlank() ? remoteAddr : "unknown";
    }

    private static String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private record RateDecision(boolean allowed, int remaining, long retryAfterSeconds) {
    }

    private static final class WindowCounter {
        private long windowStartEpochSec;
        private int count;

        private WindowCounter(long startEpochSec) {
            this.windowStartEpochSec = startEpochSec;
            this.count = 0;
        }

        private synchronized RateDecision tryConsume(long nowEpochSec, long windowSeconds, int maxRequests) {
            if (nowEpochSec - windowStartEpochSec >= windowSeconds) {
                windowStartEpochSec = nowEpochSec;
                count = 0;
            }
            if (count >= maxRequests) {
                long retryAfter = Math.max(1L, windowSeconds - (nowEpochSec - windowStartEpochSec));
                return new RateDecision(false, 0, retryAfter);
            }
            count++;
            return new RateDecision(true, Math.max(0, maxRequests - count), 0L);
        }
    }
}
