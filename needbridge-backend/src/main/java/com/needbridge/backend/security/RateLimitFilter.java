package com.needbridge.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * A small in-memory rate limiter.
 *
 * Sign-in and sign-up calls get a tight limit, because they are the usual
 * target for password guessing. Other API calls get a wide limit. Limits are
 * per client address. The counter is kept per application instance, which is
 * enough for one Render service; a cluster would need a shared store.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000;
    private static final int MAX_TRACKED_CLIENTS = 20_000;

    @Value("${app.rate-limit.auth-per-minute:20}")
    private int authPerMinute;

    @Value("${app.rate-limit.api-per-minute:300}")
    private int apiPerMinute;

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (path != null && path.startsWith("/api/v1")) {
            boolean authCall = isAuthPath(path);
            int limit = authCall ? authPerMinute : apiPerMinute;
            String key = (authCall ? "auth:" : "api:") + clientAddress(request);
            if (!allow(key, limit)) {
                response.setStatus(429);
                response.setHeader("Retry-After", "60");
                response.setContentType("application/json");
                response.getWriter().write("{\"error\":\"Too many requests. Try again in a minute.\"}");
                return;
            }
        }
        filterChain.doFilter(request, response);
    }

    private boolean isAuthPath(String path) {
        return path.startsWith("/api/v1/auth/login")
                || path.startsWith("/api/v1/auth/register")
                || path.startsWith("/api/v1/admin-auth/login")
                || path.startsWith("/api/v1/admin-auth/register");
    }

    private boolean allow(String key, int limit) {
        long now = System.currentTimeMillis();
        if (hits.size() > MAX_TRACKED_CLIENTS) {
            hits.clear();
        }
        Deque<Long> timestamps = hits.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() > WINDOW_MS) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= limit) {
                return false;
            }
            timestamps.addLast(now);
            return true;
        }
    }

    private String clientAddress(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
