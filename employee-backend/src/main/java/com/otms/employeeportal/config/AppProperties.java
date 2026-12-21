package com.otms.employeeportal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, Cors cors, Attendance attendance, RateLimit rateLimit) {
    public record Jwt(String secret, long expirationMs, long refreshExpirationMs) {}
    public record Cors(String allowedOrigins) {}
    public record Attendance(double defaultRadiusMeters, double maxGpsAccuracyMeters) {}
    public record RateLimit(int authRequestsPerMinute, int attendanceRequestsPerMinute) {}
}
