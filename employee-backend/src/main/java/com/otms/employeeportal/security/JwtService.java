package com.otms.employeeportal.security;

import com.otms.employeeportal.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Service
public class JwtService {

    private final SecretKey key;
    private final long expirationMs;

    public JwtService(AppProperties properties) {
        this.key = Keys.hmacShaKeyFor(properties.jwt().secret().getBytes(StandardCharsets.UTF_8));
        this.expirationMs = properties.jwt().expirationMs();
    }

    public String generateEmployeeToken(Long accountId, String tenantId, String employeeCode, String externalEmployeeId, String fullName) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirationMs);
        Map<String, Object> claims = new HashMap<>();
        claims.put("accountId", accountId);
        claims.put("tenantId", tenantId != null && !tenantId.isBlank() ? tenantId : "TNT-DEFAULT");
        claims.put("employeeCode", employeeCode);
        claims.put("externalEmployeeId", externalEmployeeId);
        claims.put("fullName", fullName != null ? fullName : employeeCode);
        claims.put("role", "EMPLOYEE");
        claims.put("tokenType", "ACCESS");

        return Jwts.builder()
                .subject(employeeCode)
                .claims(claims)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    public String generateAdminToken(String userId, String username, String fullName, String role, String tenantId) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + 86400000L);
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userId);
        claims.put("fullName", fullName != null ? fullName : username);
        claims.put("role", role != null ? role : "admin");
        claims.put("tenantId", tenantId != null && !tenantId.isBlank() ? tenantId : "TNT-DEFAULT");

        return Jwts.builder()
                .subject(username)
                .claims(claims)
                .issuedAt(now)
                .expiration(expiry)
                .signWith(key)
                .compact();
    }

    public Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public long getExpirationMs() {
        return expirationMs;
    }
}
