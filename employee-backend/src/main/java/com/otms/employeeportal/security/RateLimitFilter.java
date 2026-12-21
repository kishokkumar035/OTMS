package com.otms.employeeportal.security;

import com.otms.employeeportal.config.AppProperties;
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

    private final int authLimitPerMin;
    private final int attendanceLimitPerMin;
    private final Map<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public RateLimitFilter(AppProperties properties) {
        this.authLimitPerMin = properties.rateLimit().authRequestsPerMinute();
        this.attendanceLimitPerMin = properties.rateLimit().attendanceRequestsPerMinute();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String uri = request.getRequestURI();
        String method = request.getMethod();
        int limit = -1;
        String bucket = null;

        if ("POST".equalsIgnoreCase(method)
                && (uri.startsWith("/api/employee/auth/")
                    || uri.startsWith("/api/mobile/admin/auth/")
                    || uri.startsWith("/api/qr-login/"))) {
            limit = authLimitPerMin;
            bucket = "AUTH";
        } else if ("POST".equalsIgnoreCase(method)
                && (uri.equals("/api/employee/attendance/check-in")
                    || uri.equals("/api/employee/attendance/qr-check-in")
                    || uri.equals("/api/employee/attendance/check-out"))) {
            limit = attendanceLimitPerMin;
            bucket = "ATTENDANCE";
        }

        if (limit > 0) {
            String key = bucket + ":" + extractClientIp(request);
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
                response.getWriter().write("{\"status\":429,\"code\":\"RATE_LIMITED\",\"message\":\"Too many requests. Please wait a minute and try again.\"}");
                return;
            }
        }

        filterChain.doFilter(request, response);
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private static final class WindowCounter {
        final long minute;
        final AtomicInteger count = new AtomicInteger(0);
        WindowCounter(long minute) { this.minute = minute; }
    }
}
