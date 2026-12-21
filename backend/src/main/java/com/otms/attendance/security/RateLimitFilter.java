package com.otms.attendance.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@Component
public class RateLimitFilter extends OncePerRequestFilter {

    private static final int AUTH_LIMIT_PER_MIN = 20;
    private static final int KIOSK_LIMIT_PER_MIN = 60;
    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String uri = request.getRequestURI();
        String method = request.getMethod();
        int limit = -1;
        String bucket = null;

        if ("POST".equalsIgnoreCase(method) && uri.startsWith("/api/auth/")) {
            limit = AUTH_LIMIT_PER_MIN;
            bucket = "ADMIN_AUTH";
        } else if ("POST".equalsIgnoreCase(method) && uri.startsWith("/api/kiosk/")) {
            limit = KIOSK_LIMIT_PER_MIN;
            bucket = "KIOSK";
        }

        if (limit > 0) {
            String key = bucket + ":" + extractIp(request);
            long minute = Instant.now().getEpochSecond() / 60;
            WindowCounter counter = counters.compute(key, (k, existing) -> {
                if (existing == null || existing.minute != minute) {
                    return new WindowCounter(minute);
                }
                return existing;
            });
            if (counter.count.incrementAndGet() > limit) {
                response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                response.getWriter().write("{\"message\":\"Too many requests. Please wait a minute and try again.\"}");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    private String extractIp(HttpServletRequest req) {
        String fwd = req.getHeader("X-Forwarded-For");
        return (fwd != null && !fwd.isBlank()) ? fwd.split(",")[0].trim() : req.getRemoteAddr();
    }

    private static final class WindowCounter {
        final long minute;
        final AtomicInteger count = new AtomicInteger(0);
        WindowCounter(long minute) { this.minute = minute; }
    }
}
